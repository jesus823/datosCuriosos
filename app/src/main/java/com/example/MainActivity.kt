package com.example

import android.view.WindowManager
import android.os.Build
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.SystemClock
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOut
import com.example.crypto.VaultCryptoManager
import com.example.data.MessagingRepository
import com.example.notifications.DecoyNotificationHelper
import com.example.ui.VaultViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DecoyFeedScreen
import com.example.ui.screens.SecretVaultScreen
import com.example.ui.theme.DatoDiaTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {

    private var pendingFactId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Sin capturas ni vista previa; solo se permiten capturas dentro de un chat privado
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(false)
        }
        DecoyNotificationHelper.ensureChannel(this)
        pendingFactId = intent?.getStringExtra(DecoyNotificationHelper.EXTRA_FACT_ID)

        setContent {
            DatoDiaTheme {
                AppContent(
                    incomingFactId = pendingFactId,
                    onConsumeIncomingFact = { pendingFactId = null }
                )
            }
        }
    }

    private var allowCapture = false

    // Menús y diálogos del propio chat: quitan el foco sin que se haya salido de la app
    var ownPopupOpen = false

    fun setCaptureAllowed(allowed: Boolean) {
        allowCapture = allowed
        applySecureFlag(secure = !allowed)
    }

    private fun applySecureFlag(secure: Boolean) {
        if (secure) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    // Pinta todo de negro en el mismo instante en que se empieza a salir
    private fun hideNow() {
        if (allowCapture) window.decorView.foreground = ColorDrawable(Color.BLACK)
        applySecureFlag(secure = true)
    }

    private fun showAgain() {
        window.decorView.foreground = null
        applySecureFlag(secure = !allowCapture)
    }

    override fun onUserLeaveHint() {
        hideNow()
        super.onUserLeaveHint()
    }

    override fun onPause() {
        hideNow()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        showAgain()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        when {
            hasFocus -> showAgain()
            ownPopupOpen -> applySecureFlag(secure = true)
            else -> hideNow()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val factId = intent.getStringExtra(DecoyNotificationHelper.EXTRA_FACT_ID)
        if (!factId.isNullOrBlank()) {
            pendingFactId = factId
        }
    }
}

@Composable
private fun AppContent(
    incomingFactId: String?,
    onConsumeIncomingFact: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {}
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedHost(
                user = user,
                incomingFactId = incomingFactId,
                onConsumeIncomingFact = onConsumeIncomingFact,
                onSignOut = {
                    signOut(credentialManager = credentialManager, scope = scope)
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedHost(
    user: FirebaseUser,
    incomingFactId: String?,
    onConsumeIncomingFact: () -> Unit,
    onSignOut: () -> Unit
) {
    val viewModel: VaultViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                VaultViewModel(
                    appContext = app.applicationContext,
                    repository = MessagingRepository(db),
                    cryptoManager = VaultCryptoManager(app.applicationContext),
                    currentUserId = user.uid,
                    initialDisplayName = user.displayName ?: "Lector",
                    initialEmail = user.email ?: ""
                )
            }
        }
    )

    val isVaultUnlocked by viewModel.isVaultUnlocked.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val featuredFact by viewModel.featuredFact.collectAsStateWithLifecycle()
    val selectedFactDetail by viewModel.selectedFactDetail.collectAsStateWithLifecycle()
    val likedFactIds by viewModel.likedFactIds.collectAsStateWithLifecycle()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val hasNewCoverBanner by viewModel.hasNewCoverBanner.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val updateCheckResult by viewModel.updateCheckResult.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val activeConversation by viewModel.activeConversation.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val customPassphrase by viewModel.activeCustomPassphrase.collectAsStateWithLifecycle()
    val isPairing by viewModel.isPairing.collectAsStateWithLifecycle()
    val isQrCardLocked by viewModel.isQrCardLocked.collectAsStateWithLifecycle()
    val quickReplyStatus by viewModel.quickReplyStatus.collectAsStateWithLifecycle()

    LaunchedEffect(incomingFactId) {
        if (!incomingFactId.isNullOrBlank()) {
            viewModel.openCoverFactFromNotification(incomingFactId)
            onConsumeIncomingFact()
        }
    }

    // Capturas permitidas únicamente con un chat privado abierto
    val activity = LocalContext.current as? MainActivity
    val captureAllowed = isVaultUnlocked && activeConversation != null
    SideEffect { activity?.setCaptureAllowed(captureAllowed) }

    // Security safeguard: automatically disguise back to DatoDía when leaving the app
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var stoppedAt = 0L
        var mustHide = false

        // Solo se oculta si había algo privado en pantalla
        fun disguise() {
            if (viewModel.isVaultUnlocked.value) {
                mustHide = true
                activity?.window?.decorView?.alpha = 0f
            }
            activity?.setCaptureAllowed(false)
            viewModel.lockAndDisguise()
        }

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                stoppedAt = SystemClock.elapsedRealtime()
                if (viewModel.shouldAutoLockOnStop()) disguise()
            }
            if (event == Lifecycle.Event.ON_START && stoppedAt != 0L &&
                SystemClock.elapsedRealtime() - stoppedAt > 60_000L
            ) {
                disguise()
            }
            if (event == Lifecycle.Event.ON_RESUME && mustHide) {
                mustHide = false
                // Se muestra apenas se dibujan los datos curiosos, sin espera fija
                activity?.window?.decorView?.let { view ->
                    view.postOnAnimation { view.postOnAnimation { view.alpha = 1f } }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Sin animación: el cambio al disfraz es inmediato
    isVaultUnlocked.let { unlocked ->
        if (unlocked) {
            SecretVaultScreen(
                currentUserId = user.uid,
                profile = profile,
                conversationsState = conversationsState,
                activeConversation = activeConversation,
                messagesState = messagesState,
                customPassphrase = customPassphrase,
                isPairing = isPairing,
                isQrCardLocked = isQrCardLocked,
                feedbackMessage = feedbackMessage,
                onToggleQrCardLocked = { viewModel.setQrCardLocked(!isQrCardLocked) },
                onOpenConversation = viewModel::openConversation,
                onCloseConversation = viewModel::closeActiveConversation,
                onOpenSelfVault = viewModel::openSelfTestVault,
                onPairByCode = { code, onPaired ->
                    viewModel.pairWithCode(rawCode = code, openImmediately = true, onPaired = onPaired)
                },
                onScanStarted = viewModel::suppressNextAutoLock,
                onShowFeedback = viewModel::showFeedback,
                onSendMessage = viewModel::sendSecretMessage,
                onDeleteMessage = viewModel::deleteMessage,
                onDeleteConversation = viewModel::deleteConversation,
                onRenameConversation = viewModel::renameConversation,
                onUpdatePassphrase = viewModel::updateCustomPassphrase,
                onLockAndDisguise = viewModel::lockAndDisguise,
                onClearFeedback = viewModel::clearFeedback
            )
        } else {
            DecoyFeedScreen(
                selectedTab = selectedTab,
                selectedCategory = selectedCategory,
                featuredFact = featuredFact,
                selectedFactDetail = selectedFactDetail,
                likedFactIds = likedFactIds,
                notificationsEnabled = notificationsEnabled,
                hasNewCoverBanner = hasNewCoverBanner,
                profile = profile,
                updateCheckResult = updateCheckResult,
                feedbackMessage = feedbackMessage,
                onSelectTab = viewModel::selectTab,
                onSelectCategory = viewModel::selectCategory,
                onNextFact = viewModel::nextRandomFact,
                onOpenFactDetail = viewModel::openFactDetail,
                onCloseFactDetail = viewModel::closeFactDetail,
                onToggleLike = viewModel::toggleLike,
                onToggleNotifications = viewModel::setNotificationsEnabled,
                onTestNotification = viewModel::triggerTestDecoyNotification,
                onCheckUpdates = viewModel::checkForAppUpdates,
                onDownloadAndInstall = viewModel::startInAppUpdate,
                onInstallReady = viewModel::installDownloadedUpdate,
                onDismissBanner = viewModel::dismissBanner,
                onSecretUnlock = viewModel::unlockSecretVault,
                onQuickBusyReply = viewModel::sendQuickBusyReply,
                quickReplyStatus = quickReplyStatus,
                onClearFeedback = viewModel::clearFeedback,
                onSignOut = {
                    viewModel.lockAndDisguise()
                    onSignOut()
                }
            )
        }
    }
}
