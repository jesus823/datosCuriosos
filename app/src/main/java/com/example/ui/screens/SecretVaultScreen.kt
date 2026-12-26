package com.example.ui.screens

import androidx.compose.ui.graphics.Color
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Conversation
import com.example.data.CuriousFact
import com.example.data.CuriousFactsCatalog
import com.example.data.DecryptedMessage
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.qr.QrPairingHelper
import com.example.ui.components.MyQrDialog
import com.example.ui.components.QrCodeImage
import com.example.ui.theme.VaultTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SecretVaultScreen(
    currentUserId: String,
    profile: UserProfile?,
    conversationsState: UiState<List<Conversation>>,
    activeConversation: Conversation?,
    messagesState: UiState<List<DecryptedMessage>>,
    customPassphrase: String,
    isPairing: Boolean,
    isQrCardLocked: Boolean,
    feedbackMessage: String?,
    onToggleQrCardLocked: () -> Unit,
    onOpenConversation: (Conversation) -> Unit,
    onCloseConversation: () -> Unit,
    onOpenSelfVault: () -> Unit,
    onPairByCode: (String, () -> Unit) -> Unit,
    onScanStarted: () -> Unit,
    onShowFeedback: (String) -> Unit,
    onSendMessage: (String, CuriousFact) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onDeleteConversation: (Conversation) -> Unit,
    onRenameConversation: (Conversation, String) -> Unit,
    onUpdatePassphrase: (String) -> Unit,
    onLockAndDisguise: () -> Unit,
    onClearFeedback: () -> Unit
) {
    VaultTheme {
        val context = LocalContext.current
        var showMyQrDialog by remember { mutableStateOf(false) }
        val snackbarHostState = remember { SnackbarHostState() }

        val launchQrScanner: () -> Unit = {
            if (!isQrCardLocked) {
                onScanStarted()
                QrPairingHelper.startQrScan(
                    context = context,
                    onCodeScanned = { code ->
                        onPairByCode(code) {}
                    },
                    onError = { err ->
                        onShowFeedback(err)
                    }
                )
            }
        }

        LaunchedEffect(feedbackMessage) {
            if (feedbackMessage != null) {
                snackbarHostState.showSnackbar(feedbackMessage)
                onClearFeedback()
            }
        }

        if (activeConversation != null) {
            BackHandler { onCloseConversation() }
            SecretChatView(
                currentUserId = currentUserId,
                conversation = activeConversation,
                messagesState = messagesState,
                customPassphrase = customPassphrase,
                snackbarHostState = snackbarHostState,
                onBack = onCloseConversation,
                onLockAndDisguise = onLockAndDisguise,
                onSendMessage = onSendMessage,
                onDeleteMessage = onDeleteMessage,
                onUpdatePassphrase = onUpdatePassphrase
            )
        } else {
            BackHandler { onLockAndDisguise() }
            VaultConversationList(
                currentUserId = currentUserId,
                profile = profile,
                conversationsState = conversationsState,
                isPairing = isPairing,
                isQrCardLocked = isQrCardLocked,
                snackbarHostState = snackbarHostState,
                onToggleQrCardLocked = onToggleQrCardLocked,
                onOpenConversation = onOpenConversation,
                onDeleteConversation = onDeleteConversation,
                onRenameConversation = onRenameConversation,
                onScanQrClick = launchQrScanner,
                onShowMyQrClick = {
                    if (!isQrCardLocked) {
                        showMyQrDialog = true
                    }
                },
                onLockAndDisguise = onLockAndDisguise
            )
        }

        if (showMyQrDialog && !isQrCardLocked) {
            MyQrDialog(
                title = "Mi código QR cifrado",
                subtitle = "Pide a la otra persona que escanee este QR desde DatoDía para conectarse al instante.",
                inviteCode = profile?.inviteCode ?: "...",
                fingerprint = profile?.keyFingerprint,
                onDismiss = { showMyQrDialog = false }
            )
        }
    }
}

@Composable
private fun VaultConversationList(
    currentUserId: String,
    profile: UserProfile?,
    conversationsState: UiState<List<Conversation>>,
    isPairing: Boolean,
    isQrCardLocked: Boolean,
    snackbarHostState: SnackbarHostState,
    onToggleQrCardLocked: () -> Unit,
    onOpenConversation: (Conversation) -> Unit,
    onDeleteConversation: (Conversation) -> Unit,
    onRenameConversation: (Conversation, String) -> Unit,
    onScanQrClick: () -> Unit,
    onShowMyQrClick: () -> Unit,
    onLockAndDisguise: () -> Unit
) {
    var chatToDelete by remember { mutableStateOf<Conversation?>(null) }
    var confirmChatDelete by remember { mutableStateOf(false) }
    BackHandler(enabled = chatToDelete != null) { chatToDelete = null }

    if (confirmChatDelete) {
        ConfirmDeleteDialog(
            message = "¿Deseas eliminar todo el chat?",
            onCancel = { confirmChatDelete = false },
            onAccept = {
                chatToDelete?.let(onDeleteConversation)
                chatToDelete = null
                confirmChatDelete = false
            }
        )
    }

    var chatToRename by remember { mutableStateOf<Conversation?>(null) }
    var newName by remember { mutableStateOf("") }
    chatToRename?.let { chat ->
        AlertDialog(
            onDismissRequest = { chatToRename = null },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Editar nombre") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it.take(60) },
                    label = { Text("Nombre") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenameConversation(chat, newName)
                    chatToRename = null
                }) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { chatToRename = null }) { Text("Cancelar") }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Sala privada",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Cifrado ECDH · AES-256-GCM",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (chatToDelete != null) {
                        IconButton(onClick = { confirmChatDelete = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Eliminar chat",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    IconButton(
                        onClick = onLockAndDisguise,
                        modifier = Modifier.testTag("disguise_lock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = "Ocultar y volver a DatoDía",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                QrCodeImage(
                                    inviteCode = profile?.inviteCode ?: "...",
                                    size = 84.dp,
                                    contentDescription = if (isQrCardLocked) {
                                        "QR bloqueado"
                                    } else {
                                        "Toca para ampliar tu QR"
                                    },
                                    modifier = Modifier
                                        .alpha(if (isQrCardLocked) 0.55f else 1f)
                                        .clickable(
                                            enabled = !isQrCardLocked,
                                            onClick = onShowMyQrClick
                                        )
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Vincular con QR",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(end = 36.dp)
                                    )
                                    Text(
                                        text = if (isQrCardLocked) {
                                            "Bloqueado · Toca el check para desbloquear."
                                        } else {
                                            "Escanea el QR del otro celular o toca el tuyo para ampliarlo."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isQrCardLocked) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = onScanQrClick,
                                            enabled = !isPairing && !isQrCardLocked,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("vault_scan_qr_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.QrCodeScanner,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Escanear")
                                        }
                                        OutlinedButton(
                                            onClick = onShowMyQrClick,
                                            enabled = !isQrCardLocked,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("vault_show_qr_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.QrCode2,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Mi QR")
                                        }
                                    }
                                }
                            }
                            IconButton(
                                onClick = onToggleQrCardLocked,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .testTag("qr_lock_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (isQrCardLocked) {
                                        Icons.Rounded.CheckCircle
                                    } else {
                                        Icons.Rounded.RadioButtonUnchecked
                                    },
                                    contentDescription = if (isQrCardLocked) {
                                        "Desbloquear controles de QR"
                                    } else {
                                        "Bloquear controles de QR"
                                    },
                                    tint = if (isQrCardLocked) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }

                when (conversationsState) {
                    is UiState.Loading -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 40.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    is UiState.Error -> {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = conversationsState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    }

                    is UiState.Success -> {
                        val chats = conversationsState.data
                        if (chats.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(22.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.QrCodeScanner,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(40.dp)
                                        )
                                        Text(
                                            text = "Sin chats todavía",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Escanea el QR de la otra persona para conectarte en segundos sin copiar nada.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Button(
                                            onClick = onScanQrClick,
                                            enabled = !isPairing && !isQrCardLocked,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.QrCodeScanner,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Escanear QR")
                                        }
                                        
                                    }
                                }
                            }
                        } else {
                            items(chats, key = { it.id }) { conv ->
                                ConversationRow(
                                    conversation = conv,
                                    myUid = currentUserId,
                                    selected = chatToDelete?.id == conv.id,
                                    onClick = {
                                        if (chatToDelete != null) chatToDelete = null else onOpenConversation(conv)
                                    },
                                    onLongClick = { chatToDelete = conv },
                                    onAvatarClick = {
                                        newName = conv.otherName(currentUserId)
                                        chatToRename = conv
                                    }
                                )
                            }
                            
                        }
                    }
                }

                item {
                    Spacer(
                        modifier = Modifier
                            .height(24.dp)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    conversation: Conversation,
    myUid: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onAvatarClick: () -> Unit
) {
    val coverFact = CuriousFactsCatalog.factById(conversation.lastCoverFactId)
    val peerName = conversation.otherName(myUid)
    val timeLabel = remember(conversation.lastMessageAt) {
        val millis = conversation.lastMessageAt?.toDate()?.time
        if (millis != null) SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis)) else ""
    }
    val hasUnread = conversation.hasUnreadCover && conversation.lastSenderUid != myUid

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("conversation_row_${conversation.id}")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .size(48.dp)
                    .clickable(onClickLabel = "Editar nombre", onClick = onAvatarClick)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = peerName.firstOrNull()?.uppercase() ?: "?",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = peerName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Disfraz actual: ${coverFact.category}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (hasUnread) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("unread_badge_${conversation.id}")
                ) {
                    Text(
                        text = "Nuevo\nmensaje",
                        color = MaterialTheme.colorScheme.onError,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (hasUnread) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun ConfirmDeleteDialog(
    message: String,
    onAccept: () -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        shape = RoundedCornerShape(28.dp),
        title = { Text(message) },
        // Material coloca confirmButton a la derecha
        confirmButton = {
            Button(
                onClick = onAccept,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1976D2), contentColor = Color.White)
            ) { Text("Aceptar") }
        },
        dismissButton = {
            Button(
                onClick = onCancel,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F), contentColor = Color.White)
            ) { Text("Cancelar") }
        }
    )
}
