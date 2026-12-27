package com.example.ui

import kotlinx.coroutines.flow.combine
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.crypto.DeviceIdentityKeys
import com.example.crypto.VaultCryptoManager
import com.example.data.Conversation
import com.example.data.CuriousFact
import com.example.data.CuriousFactsCatalog
import com.example.data.DecryptedMessage
import com.example.data.EncryptedMessage
import com.example.data.MessagingRepository
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.notifications.DecoyNotificationHelper
import com.example.notifications.PushAvisos
import com.example.updates.AppUpdateChecker
import com.example.updates.InstallLaunchResult
import com.example.updates.UpdateCheckResult
import java.io.File
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.crypto.SecretKey

enum class QuickReplyStatus { IDLE, SENT, READ }

class VaultViewModel(
    private val appContext: Context,
    private val repository: MessagingRepository,
    private val cryptoManager: VaultCryptoManager,
    val currentUserId: String,
    private val initialDisplayName: String,
    private val initialEmail: String
) : ViewModel() {

    private val _profile = MutableStateFlow<UserProfile?>(null)
    val profile: StateFlow<UserProfile?> = _profile.asStateFlow()

    private val _identityKeys = MutableStateFlow<DeviceIdentityKeys?>(null)

    private val _isVaultUnlocked = MutableStateFlow(false)
    val isVaultUnlocked: StateFlow<Boolean> = _isVaultUnlocked.asStateFlow()

    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    private val _selectedCategory = MutableStateFlow("Todos")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _featuredFact = MutableStateFlow(CuriousFactsCatalog.allFacts.first())
    val featuredFact: StateFlow<CuriousFact> = _featuredFact.asStateFlow()

    private val _selectedFactDetail = MutableStateFlow<CuriousFact?>(null)
    val selectedFactDetail: StateFlow<CuriousFact?> = _selectedFactDetail.asStateFlow()

    private val _activeConversation = MutableStateFlow<Conversation?>(null)
    val activeConversation: StateFlow<Conversation?> = _activeConversation.asStateFlow()

    private val _messagesState = MutableStateFlow<UiState<List<DecryptedMessage>>>(UiState.Success(emptyList()))
    val messagesState: StateFlow<UiState<List<DecryptedMessage>>> = _messagesState.asStateFlow()

    private val _hasNewCoverBanner = MutableStateFlow(false)
    val hasNewCoverBanner: StateFlow<Boolean> = _hasNewCoverBanner.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _isPairing = MutableStateFlow(false)
    val isPairing: StateFlow<Boolean> = _isPairing.asStateFlow()

    private val _activeCustomPassphrase = MutableStateFlow("")
    val activeCustomPassphrase: StateFlow<String> = _activeCustomPassphrase.asStateFlow()

    private val _updateCheckResult = MutableStateFlow<UpdateCheckResult>(UpdateCheckResult.Idle)
    val updateCheckResult: StateFlow<UpdateCheckResult> = _updateCheckResult.asStateFlow()

    private var messagesJob: Job? = null
    private var lastObservedCoverKey: String? = null
    private var initialSnapshotLoaded = false
    private var skipNextAutoLock = false

    val likedFactIds: StateFlow<Set<String>> = cryptoManager.likedFactIdsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptySet())

    val notificationsEnabled: StateFlow<Boolean> = cryptoManager.notificationsEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), true)

    val isQrCardLocked: StateFlow<Boolean> = cryptoManager.qrCardLockedFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    // Chats eliminados en este teléfono: id -> fecha del último mensaje al eliminar
    private val hiddenPrefs = appContext.getSharedPreferences("hidden_chats_$currentUserId", Context.MODE_PRIVATE)
    private val _hiddenChats = MutableStateFlow(
        hiddenPrefs.all.mapValues { (it.value as? Long) ?: 0L }
    )

    // Chats con mensajes sin leer en este teléfono: la alerta sigue hasta leerlos
    private val pendingPrefs = appContext.getSharedPreferences("pending_reads_$currentUserId", Context.MODE_PRIVATE)

    private fun refreshBanner() {
        _hasNewCoverBanner.value = pendingPrefs.all.isNotEmpty()
    }

    private fun clearPending(conversationId: String) {
        pendingPrefs.edit().remove(conversationId).apply()
        refreshBanner()
        if (pendingPrefs.all.isEmpty()) DecoyNotificationHelper.cancelReminder(appContext)
    }

    fun deleteConversation(conversation: Conversation) {
        clearPending(conversation.id)
        forgetSentMessage(conversation.id)
        val cutoff = conversation.lastMessageAt?.toDate()?.time ?: System.currentTimeMillis()
        hiddenPrefs.edit().putLong(conversation.id, cutoff).apply()
        _hiddenChats.value = _hiddenChats.value + (conversation.id to cutoff)
        // El contacto se queda en la lista, solo se vacía el chat
        viewModelScope.launch { repository.markConversationRead(conversation) }
    }

    // Nombres personalizados, guardados solo en este teléfono
    private val namePrefs = appContext.getSharedPreferences("chat_names_$currentUserId", Context.MODE_PRIVATE)
    private val _chatNames = MutableStateFlow(
        namePrefs.all.mapValues { it.value.toString() }
    )

    fun renameConversation(conversation: Conversation, newName: String) {
        val name = newName.trim().take(60)
        namePrefs.edit().apply {
            if (name.isEmpty()) remove(conversation.id) else putString(conversation.id, name)
        }.apply()
        _chatNames.value = if (name.isEmpty()) {
            _chatNames.value - conversation.id
        } else {
            _chatNames.value + (conversation.id to name)
        }
    }

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        repository.observeConversations(currentUserId)
            .combine(_chatNames) { chats, names ->
                chats.filter { !it.isSelfVault() }.map { chat ->
                    val name = names[chat.id]
                    when {
                        name == null -> chat
                        chat.creatorUid == currentUserId -> chat.copy(peerName = name)
                        else -> chat.copy(creatorName = name)
                    }
                }
            }
            .map<List<Conversation>, UiState<List<Conversation>>> { conversations ->
                handleIncomingCoverSignals(conversations)
                UiState.Success(conversations)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing conversations", rootError)
                emit(UiState.Error("No pudimos sincronizar en este momento."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    init {
        PushAvisos.subscribe(currentUserId)
        // Un dato nuevo cada vez que se abre la app
        nextRandomFact()
        // Borra copias descifradas de sesiones anteriores
        File(appContext.cacheDir, "adjuntos").deleteRecursively()
        viewModelScope.launch {
            AppUpdateChecker.cleanupCachedUpdates(appContext)
            val keys = cryptoManager.getOrCreateIdentityKeys(currentUserId)
            _identityKeys.value = keys
            val result = repository.ensureUserProfile(
                displayName = initialDisplayName,
                email = initialEmail,
                publicKeyBase64 = keys.publicKeyBase64,
                fingerprint = keys.fingerprint
            )
            result.onSuccess { userProfile ->
                _profile.value = userProfile
            }.onFailure { err ->
                Log.w(TAG, "Profile sync warning: ${err.message}")
            }
        }
    }

    private fun handleIncomingCoverSignals(conversations: List<Conversation>) {
        // Keep active conversation metadata fresh
        val currentActive = _activeConversation.value
        if (currentActive != null) {
            conversations.firstOrNull { it.id == currentActive.id }?.let { updated ->
                _activeConversation.value = updated
            }
        }

        conversations
            .filter { it.hasUnreadCover && (it.lastSenderUid != currentUserId || it.isSelfVault()) }
            .filter { it.id != _activeConversation.value?.id }
            .forEach { pendingPrefs.edit().putBoolean(it.id, true).apply() }
        refreshBanner()
        if (pendingPrefs.all.isNotEmpty()) DecoyNotificationHelper.scheduleReminder(appContext)

        val latestIncoming = conversations
            .filter { it.hasUnreadCover && (it.lastSenderUid != currentUserId || it.isSelfVault()) }
            .maxByOrNull { it.lastMessageAt?.toDate()?.time ?: 0L }

        if (latestIncoming != null) {
            val signalKey = "${latestIncoming.id}_${latestIncoming.lastMessageAt?.seconds ?: 0L}"
            if (initialSnapshotLoaded && signalKey != lastObservedCoverKey) {
                lastObservedCoverKey = signalKey
                if (!_isVaultUnlocked.value) {
                    viewModelScope.launch {
                        val fact = CuriousFactsCatalog.onlineFact()
                        _featuredFact.value = fact
                        if (notificationsEnabled.value) {
                            val lastSaved = cryptoManager.getLastNotifiedMessageId()
                            if (lastSaved != signalKey) {
                                cryptoManager.setLastNotifiedMessageId(signalKey)
                                DecoyNotificationHelper.showCuriousFactNotification(appContext, fact)
                            }
                        }
                    }
                }
            } else if (!initialSnapshotLoaded) {
                lastObservedCoverKey = signalKey
            }
        }
        initialSnapshotLoaded = true
    }

    fun openCoverFactFromNotification(factId: String?) {
        if (!factId.isNullOrBlank()) {
            _featuredFact.value = CuriousFactsCatalog.factById(factId)
            _selectedTab.value = 0
            _isVaultUnlocked.value = false
        }
    }

    fun selectTab(tab: Int) {
        _selectedTab.value = tab
    }

    fun selectCategory(category: String) {
        _selectedCategory.value = category
    }

    fun openFactDetail(fact: CuriousFact) {
        _selectedFactDetail.value = fact
    }

    fun closeFactDetail() {
        _selectedFactDetail.value = null
    }

    fun nextRandomFact() {
        viewModelScope.launch { _featuredFact.value = CuriousFactsCatalog.onlineFact() }
    }

    fun toggleLike(factId: String) {
        viewModelScope.launch {
            cryptoManager.toggleLikedFact(factId)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            cryptoManager.setNotificationsEnabled(enabled)
        }
    }

    fun setQrCardLocked(locked: Boolean) {
        viewModelScope.launch {
            cryptoManager.setQrCardLocked(locked)
        }
    }

    fun checkForAppUpdates() {
        viewModelScope.launch {
            _updateCheckResult.value = UpdateCheckResult.Checking
            val result = AppUpdateChecker.checkLatestRelease(
                currentVersionName = BuildConfig.VERSION_NAME
            )
            if (result is UpdateCheckResult.UpToDate) {
                AppUpdateChecker.cleanupCachedUpdates(appContext)
            }
            _updateCheckResult.value = result
        }
    }

    fun startInAppUpdate(
        apkUrl: String,
        remoteVersion: String,
        releaseNotes: String,
        releaseUrl: String
    ) {
        viewModelScope.launch {
            _updateCheckResult.value = UpdateCheckResult.Downloading(
                remoteVersion = remoteVersion,
                progressPercent = 0,
                downloadedMb = 0f,
                totalMb = 0f
            )
            val downloadResult = AppUpdateChecker.downloadApkToCache(
                context = appContext,
                apkUrl = apkUrl,
                currentVersionName = BuildConfig.VERSION_NAME,
                onProgress = { percent, dlMb, totalMb ->
                    _updateCheckResult.value = UpdateCheckResult.Downloading(
                        remoteVersion = remoteVersion,
                        progressPercent = percent,
                        downloadedMb = dlMb,
                        totalMb = totalMb
                    )
                }
            )
            downloadResult.onSuccess { apkFile ->
                launchOrShowReady(apkFile, remoteVersion, releaseNotes, releaseUrl)
            }.onFailure { err ->
                _updateCheckResult.value = UpdateCheckResult.Error(
                    err.message ?: "No se pudo descargar la actualización."
                )
            }
        }
    }

    fun installDownloadedUpdate(
        apkFilePath: String,
        remoteVersion: String,
        releaseNotes: String,
        releaseUrl: String
    ) {
        launchOrShowReady(File(apkFilePath), remoteVersion, releaseNotes, releaseUrl)
    }

    private fun launchOrShowReady(
        apkFile: File,
        remoteVersion: String,
        releaseNotes: String,
        releaseUrl: String
    ) {
        when (val result = AppUpdateChecker.launchApkInstaller(appContext, apkFile)) {
            InstallLaunchResult.Launched -> {
                _updateCheckResult.value = UpdateCheckResult.ReadyToInstall(
                    remoteVersion = remoteVersion,
                    apkFilePath = apkFile.absolutePath,
                    releaseNotes = releaseNotes,
                    releaseUrl = releaseUrl,
                    statusNote = "Instalador abierto. El archivo temporal se borrará automáticamente al abrir la nueva versión."
                )
            }
            InstallLaunchResult.PermissionRequested -> {
                _updateCheckResult.value = UpdateCheckResult.ReadyToInstall(
                    remoteVersion = remoteVersion,
                    apkFilePath = apkFile.absolutePath,
                    releaseNotes = releaseNotes,
                    releaseUrl = releaseUrl,
                    statusNote = "Activa «Instalar apps desconocidas» para DatoDía en Ajustes, regresa aquí y pulsa «Instalar ahora»."
                )
            }
            is InstallLaunchResult.Failed -> {
                _updateCheckResult.value = UpdateCheckResult.Error(result.message)
            }
        }
    }

    fun dismissBanner() {
        _hasNewCoverBanner.value = false
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun showFeedback(message: String) {
        _feedbackMessage.value = message
    }

    fun suppressNextAutoLock() {
        skipNextAutoLock = true
    }

    fun shouldAutoLockOnStop(): Boolean {
        return if (skipNextAutoLock) {
            skipNextAutoLock = false
            false
        } else {
            true
        }
    }

    fun unlockSecretVault() {
        _isVaultUnlocked.value = true
        _selectedFactDetail.value = null
    }

    fun lockAndDisguise() {
        _isVaultUnlocked.value = false
        _activeConversation.value = null
        messagesJob?.cancel()
        messagesJob = null
        _messagesState.value = UiState.Success(emptyList())
    }

    fun openConversation(conversation: Conversation) {
        _activeConversation.value = conversation
        _messagesState.value = UiState.Loading
        messagesJob?.cancel()
        messagesJob = viewModelScope.launch {
            val savedPass = cryptoManager.getCustomPassphrase(currentUserId, conversation.id)
            _activeCustomPassphrase.value = savedPass
            repository.markConversationRead(conversation)

            repository.observeMessages(conversation.id, currentUserId)
                .map { allMessages ->
                    val cutoff = _hiddenChats.value[conversation.id] ?: 0L
                    val rawList = allMessages.filter { (it.createdAt?.toDate()?.time ?: Long.MAX_VALUE) > cutoff }
                    val secretKey = buildSecretKey(conversation, savedPass)
                    rawList.map { msg -> decryptOne(msg, secretKey) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing messages", firestoreError ?: error)
                    _messagesState.value = UiState.Error("No se pudo cargar el historial cifrado.")
                }
                .collect { decrypted ->
                    _messagesState.value = UiState.Success(decrypted)
                    // Abrió el chat y los mensajes ya están en pantalla
                    if (decrypted.isNotEmpty()) clearPending(conversation.id)
                    val unreadIncoming = decrypted.filter { !it.readByPeer && it.senderUid != currentUserId }
                    if (unreadIncoming.isNotEmpty()) {
                        unreadIncoming.forEach { unread ->
                            repository.markMessageRead(conversation.id, unread.id)
                        }
                        repository.markConversationRead(conversation)
                    }
                }
        }
    }

    fun closeActiveConversation() {
        _activeConversation.value = null
        messagesJob?.cancel()
        messagesJob = null
        _messagesState.value = UiState.Success(emptyList())
    }

    fun openSelfTestVault() {
        val currentProfile = _profile.value ?: return
        viewModelScope.launch {
            _isPairing.value = true
            repository.openOrCreateSelfVault(currentProfile)
                .onSuccess { conv ->
                    openConversation(conv)
                }
                .onFailure {
                    _feedbackMessage.value = "No se pudo abrir la bóveda de prueba."
                }
            _isPairing.value = false
        }
    }

    fun pairWithCode(
        rawCode: String,
        openImmediately: Boolean = true,
        onPaired: () -> Unit = {}
    ) {
        val currentProfile = _profile.value ?: run {
            _feedbackMessage.value = "Espera un momento mientras se sincroniza tu clave."
            return
        }
        viewModelScope.launch {
            _isPairing.value = true
            repository.pairByInviteCode(rawCode, currentProfile)
                .onSuccess { pairing ->
                    _feedbackMessage.value = if (openImmediately) {
                        "Conectado con ${pairing.peerName} (E2EE listo)."
                    } else {
                        "Contacto vinculado correctamente."
                    }
                    if (openImmediately) {
                        openConversation(pairing.conversation)
                    }
                    onPaired()
                }
                .onFailure { err ->
                    _feedbackMessage.value = err.message ?: "No se pudo vincular el QR."
                }
            _isPairing.value = false
        }
    }

    fun updateCustomPassphrase(passphrase: String) {
        val conv = _activeConversation.value ?: return
        viewModelScope.launch {
            cryptoManager.saveCustomPassphrase(currentUserId, conv.id, passphrase)
            _activeCustomPassphrase.value = passphrase
            repository.syncConversationCustomSaltFlag(conv.id, passphrase.isNotBlank())
            openConversation(conv)
            _feedbackMessage.value = if (passphrase.isBlank()) {
                "Se restauró la clave automática ECDH."
            } else {
                "Clave adicional aplicada a este chat."
            }
        }
    }

    private val _quickReplyStatus = MutableStateFlow(QuickReplyStatus.IDLE)
    val quickReplyStatus: StateFlow<QuickReplyStatus> = _quickReplyStatus.asStateFlow()

    private var lastQuickReplyAtMillis = 0L

    // La carita resume todos los chats: chat -> último mensaje mío que aún no leen.
    // Se guarda para que no se pierda al cerrar la app.
    private val facePrefs = appContext.getSharedPreferences("face_pending_$currentUserId", Context.MODE_PRIVATE)
    private val faceJobs = mutableMapOf<String, Job>()

    init {
        facePrefs.all.forEach { (conversationId, value) ->
            if (value is String) watchSentMessage(conversationId, value)
        }
        refreshFace()
    }

    private fun refreshFace() {
        val saved = facePrefs.all
        _quickReplyStatus.value = when {
            // Basta con que uno no haya leído para seguir esperando
            saved.values.any { it is String } -> QuickReplyStatus.SENT
            saved[FACE_READ_KEY] == true -> QuickReplyStatus.READ
            else -> QuickReplyStatus.IDLE
        }
    }

    private fun trackSentMessage(conversationId: String, messageId: String) {
        facePrefs.edit().putString(conversationId, messageId).apply()
        watchSentMessage(conversationId, messageId)
        refreshFace()
    }

    private fun watchSentMessage(conversationId: String, messageId: String) {
        faceJobs.remove(conversationId)?.cancel()
        faceJobs[conversationId] = viewModelScope.launch {
            repository.observeMessages(conversationId, currentUserId)
                .filter { list -> list.any { it.id == messageId && it.readByPeer } }
                .take(1)
                .catch { error -> Log.w(TAG, "Message status error", error) }
                .collect {
                    facePrefs.edit().remove(conversationId).putBoolean(FACE_READ_KEY, true).apply()
                    refreshFace()
                }
        }
    }

    // El mensaje o el chat se borró: ya no se espera esa lectura
    private fun forgetSentMessage(conversationId: String) {
        faceJobs.remove(conversationId)?.cancel()
        facePrefs.edit().remove(conversationId).apply()
        refreshFace()
    }

    private fun resetFace() {
        faceJobs.values.forEach { it.cancel() }
        faceJobs.clear()
        facePrefs.edit().clear().apply()
        refreshFace()
    }

    fun sendQuickBusyReply(reset: Boolean) {
        if (reset) {
            // Solo se puede reiniciar cuando ya fue leído
            if (_quickReplyStatus.value != QuickReplyStatus.READ) return
            // Mantener presionado: volver a gris
            resetFace()
            lastQuickReplyAtMillis = 0L
            return
        }
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastQuickReplyAtMillis < QUICK_REPLY_COOLDOWN_MILLIS) return

        val currentChats = (conversationsState.value as? UiState.Success)?.data ?: return
        val pairedChats = currentChats.filter { !it.isSelfVault() }
        val target = pairedChats
            .filter { it.hasUnreadCover && it.lastSenderUid != currentUserId }
            .maxByOrNull { it.lastMessageAt?.toDate()?.time ?: 0L }
            ?: pairedChats.maxByOrNull { it.lastMessageAt?.toDate()?.time ?: 0L }
            ?: return

        lastQuickReplyAtMillis = now
        viewModelScope.launch {
            val savedPass = cryptoManager.getCustomPassphrase(currentUserId, target.id)
            val secretKey = buildSecretKey(target, savedPass)
            if (secretKey == null) {
                Log.w(TAG, "Quick reply skipped: key unavailable")
                return@launch
            }
            val coverFact = CuriousFactsCatalog.randomFact(excludingId = _featuredFact.value.id)
            val encrypted = cryptoManager.encryptMessage(QUICK_BUSY_MESSAGE, secretKey)
            repository.sendEncryptedMessage(
                conversation = target,
                ciphertextBase64 = encrypted.ciphertextBase64,
                ivBase64 = encrypted.ivBase64,
                coverFact = coverFact
            ).onSuccess { messageId ->
                trackSentMessage(target.id, messageId)
            }.onFailure { err ->
                Log.w(TAG, "Quick reply failed: ${err.message}")
            }
        }
    }

    fun sendSecretMessage(plaintext: String, coverFact: CuriousFact) {
        val conv = _activeConversation.value ?: return
        val cleanText = plaintext.trim()
        if (cleanText.isEmpty()) return

        viewModelScope.launch {
            val secretKey = buildSecretKey(conv, _activeCustomPassphrase.value)
            if (secretKey == null) {
                _feedbackMessage.value = "No se pudo derivar la clave cifrada en este dispositivo."
                return@launch
            }
            val encrypted = cryptoManager.encryptMessage(cleanText, secretKey)
            repository.sendEncryptedMessage(
                conversation = conv,
                ciphertextBase64 = encrypted.ciphertextBase64,
                ivBase64 = encrypted.ivBase64,
                coverFact = coverFact
            ).onSuccess { messageId ->
                if (!conv.isSelfVault()) trackSentMessage(conv.id, messageId)
                // If testing in personal vault, also trigger the real innocent decoy notification!
                if (conv.isSelfVault() && notificationsEnabled.value) {
                    _featuredFact.value = coverFact
                    DecoyNotificationHelper.showCuriousFactNotification(appContext, coverFact)
                }
            }.onFailure { err ->
                _feedbackMessage.value = err.message ?: "No se pudo enviar el mensaje cifrado."
            }
        }
    }

    // El selector o la cámara ya volvieron: se reactiva el bloqueo automático
    fun allowAutoLock() {
        skipNextAutoLock = false
    }

    fun sendFile(uri: android.net.Uri) {
        val conv = _activeConversation.value ?: return
        val passphrase = _activeCustomPassphrase.value
        viewModelScope.launch {
            val key = buildSecretKey(conv, passphrase) ?: return@launch
            _feedbackMessage.value = "Enviando archivo…"
            try {
                val file = FileTransfer.upload(appContext, uri, conv.id, currentUserId, key, cryptoManager)
                val encrypted = cryptoManager.encryptMessage(file.toMessage(), key)
                repository.sendEncryptedMessage(
                    conversation = conv,
                    ciphertextBase64 = encrypted.ciphertextBase64,
                    ivBase64 = encrypted.ivBase64,
                    coverFact = CuriousFactsCatalog.randomFact()
                ).getOrThrow()
                _feedbackMessage.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "File send failed", e)
                _feedbackMessage.value = e.message ?: "No se pudo enviar el archivo."
            }
        }
    }

    fun openFile(file: Attachment, onReady: (File) -> Unit) {
        val conv = _activeConversation.value ?: return
        viewModelScope.launch {
            val key = buildSecretKey(conv, _activeCustomPassphrase.value) ?: return@launch
            try {
                val local = FileTransfer.download(appContext, conv.id, file, key, cryptoManager)
                // Si ya saliste del chat no se abre nada
                if (_isVaultUnlocked.value && _activeConversation.value?.id == conv.id) onReady(local)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "File open failed", e)
                _feedbackMessage.value = "No se pudo abrir el archivo."
            }
        }
    }

    fun deleteMessage(messageId: String) {
        val conv = _activeConversation.value ?: return
        if (messageId == facePrefs.getString(conv.id, null)) forgetSentMessage(conv.id)
        val file = (_messagesState.value as? UiState.Success)?.data
            ?.firstOrNull { it.id == messageId }
            ?.let { Attachment.parse(it.plaintext) }
        viewModelScope.launch {
            if (file != null) {
                runCatching { FileTransfer.delete(appContext, conv.id, file) }
            }
            repository.deleteOwnMessage(conv.id, messageId)
                .onFailure {
                    _feedbackMessage.value = "No se pudo eliminar el mensaje."
                }
        }
    }

    fun triggerTestDecoyNotification() {
        val fact = _featuredFact.value
        DecoyNotificationHelper.showCuriousFactNotification(appContext, fact)
        _feedbackMessage.value = "Notificación de prueba enviada: «${fact.category}»."
    }

    private fun buildSecretKey(conversation: Conversation, passphrase: String): SecretKey? {
        val myKeys = _identityKeys.value ?: return null
        return try {
            val peerPub = if (conversation.isSelfVault()) {
                myKeys.publicKeyBase64
            } else {
                conversation.otherPubKey(currentUserId)
            }
            cryptoManager.deriveConversationKey(
                myPrivateKeyBase64 = myKeys.privateKeyBase64,
                peerPublicKeyBase64 = peerPub,
                conversationId = conversation.id,
                optionalPassphrase = passphrase
            )
        } catch (e: Exception) {
            Log.e(TAG, "Key derivation failed", e)
            null
        }
    }

    private fun decryptOne(msg: EncryptedMessage, secretKey: SecretKey?): DecryptedMessage {
        if (secretKey == null) {
            return DecryptedMessage(
                id = msg.id,
                conversationId = msg.conversationId,
                senderUid = msg.senderUid,
                plaintext = "🔒 Clave no disponible en este dispositivo",
                decryptionOk = false,
                coverFactId = msg.coverFactId,
                coverCategory = msg.coverCategory,
                readByPeer = msg.readByPeer,
                createdAt = msg.createdAt
            )
        }
        val result = cryptoManager.decryptMessage(msg.ciphertextBase64, msg.ivBase64, secretKey)
        return if (result.isSuccess) {
            DecryptedMessage(
                id = msg.id,
                conversationId = msg.conversationId,
                senderUid = msg.senderUid,
                plaintext = result.getOrDefault(""),
                decryptionOk = true,
                coverFactId = msg.coverFactId,
                coverCategory = msg.coverCategory,
                readByPeer = msg.readByPeer,
                createdAt = msg.createdAt
            )
        } else {
            DecryptedMessage(
                id = msg.id,
                conversationId = msg.conversationId,
                senderUid = msg.senderUid,
                plaintext = "🔒 No se pudo descifrar (verifica la clave compartida)",
                decryptionOk = false,
                coverFactId = msg.coverFactId,
                coverCategory = msg.coverCategory,
                readByPeer = msg.readByPeer,
                createdAt = msg.createdAt
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        messagesJob?.cancel()
    }

    private companion object {
        const val TAG = "VaultVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val FACE_READ_KEY = "__leido__"
        const val QUICK_BUSY_MESSAGE = "ahora respondo, no puedo en este momento"
        const val QUICK_REPLY_COOLDOWN_MILLIS = 2000L
    }
}
