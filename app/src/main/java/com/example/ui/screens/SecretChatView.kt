package com.example.ui.screens

import java.io.File
import android.graphics.ImageDecoder
import android.os.Build
import com.example.MainActivity
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.ui.VaultViewModel
import com.example.ui.Attachment
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.core.content.FileProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.compose.rememberLauncherForActivityResult
import android.net.Uri
import android.graphics.BitmapFactory
import android.content.Intent
import android.content.ActivityNotFoundException
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Close
import androidx.activity.compose.BackHandler
import android.os.SystemClock
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Conversation
import com.example.data.CuriousFact
import com.example.data.CuriousFactsCatalog
import com.example.data.DecryptedMessage
import com.example.data.UiState
import com.example.ui.theme.VaultBubbleIncoming
import com.example.ui.theme.VaultBubbleOutgoing
import com.example.ui.theme.VaultReadBlue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SecretChatView(
    currentUserId: String,
    conversation: Conversation,
    messagesState: UiState<List<DecryptedMessage>>,
    customPassphrase: String,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onLockAndDisguise: () -> Unit,
    onSendMessage: (String, CuriousFact) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onUpdatePassphrase: (String) -> Unit
) {
    var draft by remember { mutableStateOf("") }
    var showPassphraseDialog by remember { mutableStateOf(false) }
    var selectedIds by remember(conversation.id) { mutableStateOf<Set<String>>(emptySet()) }
    var confirmDelete by remember { mutableStateOf(false) }
    BackHandler(enabled = selectedIds.isNotEmpty()) { selectedIds = emptySet() }

    val messages = (messagesState as? UiState.Success)?.data.orEmpty()

    val vm: VaultViewModel = viewModel(key = currentUserId)
    val context = LocalContext.current
    var preview by remember { mutableStateOf<File?>(null) }
    var cameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }

    fun picked(uri: Uri?) {
        vm.allowAutoLock()
        if (uri != null) vm.sendFile(uri)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked(it) }
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked(it) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        picked(if (ok) cameraUri else null)
    }
    var attachMenu by remember { mutableStateOf(false) }

    fun open(file: Attachment) = vm.openFile(file) { local ->
        if (file.mime.startsWith("image/")) {
            preview = local
        } else {
            try {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", local)
                context.startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, file.mime)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                )
            } catch (e: ActivityNotFoundException) {
                vm.showFeedback("No tienes una app para abrir este archivo.")
            }
        }
    }

    // Avisa a la actividad que hay un menú o diálogo propio abierto
    val popupOpen = attachMenu || showPassphraseDialog || confirmDelete
    SideEffect { (context as? MainActivity)?.ownPopupOpen = popupOpen }
    DisposableEffect(Unit) {
        onDispose { (context as? MainActivity)?.ownPopupOpen = false }
    }

    val listState = rememberLazyListState()
    val messageCount = messages.size

    LaunchedEffect(messageCount) {
        if (messageCount > 0) {
            listState.animateScrollToItem(messageCount - 1)
        }
    }

    val dotColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            // El aviso queda por encima de la caja de texto y de los botones del teléfono
            SnackbarHost(
                snackbarHostState,
                modifier = Modifier.navigationBarsPadding().imePadding().padding(bottom = 76.dp)
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.statusBars)
                .imePadding()
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (selectedIds.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancelar selección")
                        }
                        Text(
                            text = "${selectedIds.size} seleccionados",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Eliminar")
                        }
                    }
                } else
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Volver a la lista",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = conversation.otherName(currentUserId).firstOrNull()?.uppercase() ?: "?",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = conversation.otherName(currentUserId),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = if (customPassphrase.isNotBlank()) "E2EE + clave extra" else "Cifrado extremo a extremo",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                    }
                    IconButton(
                        onClick = { showPassphraseDialog = true },
                        modifier = Modifier.testTag("chat_key_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = "Clave compartida adicional",
                            tint = if (customPassphrase.isNotBlank()) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onLockAndDisguise,
                        modifier = Modifier.testTag("chat_disguise_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = "Disfrazar inmediatamente",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .drawBehind {
                        val step = 28.dp.toPx()
                        var y = step / 2f
                        while (y < size.height) {
                            var x = step / 2f
                            while (x < size.width) {
                                drawCircle(
                                    color = dotColor,
                                    radius = 1.4.dp.toPx(),
                                    center = Offset(x, y)
                                )
                                x += step
                            }
                            y += step
                        }
                    }
            ) {
                when (messagesState) {
                    is UiState.Loading -> {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    is UiState.Error -> {
                        Text(
                            text = messagesState.message,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp)
                        )
                    }

                    is UiState.Success -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 6.dp)
                                ) {
                                    Text(
                                        text = "Los mensajes se cifran con AES-256-GCM antes de salir de tu teléfono. En la notificación solo aparece el dato curioso elegido.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            if (messages.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 36.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (conversation.isSelfVault()) {
                                                "Escribe un mensaje de prueba abajo.\nRecibirás una notificación de «dato curioso» real."
                                            } else {
                                                "Envía el primer mensaje cifrado."
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            items(messages, key = { it.id }) { msg ->
                                val isMine = msg.senderUid == currentUserId
                                val toggle = {
                                    if (isMine) {
                                        selectedIds = if (msg.id in selectedIds) selectedIds - msg.id else selectedIds + msg.id
                                    }
                                }
                                ChatBubble(
                                    message = msg,
                                    isMine = isMine,
                                    selected = msg.id in selectedIds,
                                    onClick = {
                                        if (selectedIds.isNotEmpty()) toggle()
                                        else Attachment.parse(msg.plaintext)?.let { open(it) }
                                    },
                                    onLongPress = toggle,
                                    loadImage = { file, ready -> vm.openFile(file, ready) }
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 8.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it.take(1500) },
                            placeholder = { Text("Mensaje cifrado...") },
                            shape = RoundedCornerShape(24.dp),
                            maxLines = 4,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("secret_message_input")
                        )

                        Box {
                            IconButton(onClick = { attachMenu = true }, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Rounded.AttachFile, contentDescription = "Adjuntar")
                            }
                            DropdownMenu(expanded = attachMenu, onDismissRequest = { attachMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Galería") },
                                    onClick = {
                                        attachMenu = false
                                        vm.suppressNextAutoLock()
                                        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Documento u otro archivo") },
                                    onClick = {
                                        attachMenu = false
                                        vm.suppressNextAutoLock()
                                        documents.launch(arrayOf("*/*"))
                                    }
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                val photo = File(context.cacheDir, "adjuntos/foto_${System.currentTimeMillis()}.jpg")
                                photo.parentFile?.mkdirs()
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photo)
                                cameraUri = uri
                                vm.suppressNextAutoLock()
                                try {
                                    camera.launch(uri)
                                } catch (e: ActivityNotFoundException) {
                                    vm.allowAutoLock()
                                    vm.showFeedback("No se encontró una cámara.")
                                }
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(Icons.Rounded.PhotoCamera, contentDescription = "Tomar foto")
                        }

                        Surface(
                            shape = CircleShape,
                            color = if (draft.isNotBlank()) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    val text = draft.trim()
                                    if (text.isNotEmpty()) {
                                        onSendMessage(text, CuriousFactsCatalog.randomFact())
                                        draft = ""
                                    }
                                },
                                enabled = draft.isNotBlank(),
                                modifier = Modifier.testTag("send_secret_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Enviar mensaje cifrado",
                                    tint = if (draft.isNotBlank()) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    preview?.let { image ->
        val full by produceState<ImageBitmap?>(null, image) {
            value = withContext(Dispatchers.IO) { decodeImage(image, 2000) }
        }
        BackHandler { preview = null }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable { preview = null },
            contentAlignment = Alignment.Center
        ) {
            full?.let {
                Image(it, contentDescription = "Foto", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
        }
    }

    if (showPassphraseDialog) {
        var passInput by remember(customPassphrase) { mutableStateOf(customPassphrase) }
        AlertDialog(
            onDismissRequest = { showPassphraseDialog = false },
            title = { Text("Clave extra opcional") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Además del cifrado automático ECDH, pueden acordar en persona una palabra clave. Déjalo vacío para usar solo ECDH.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = passInput,
                        onValueChange = { passInput = it.take(64) },
                        label = { Text("Palabra clave compartida") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdatePassphrase(passInput)
                    showPassphraseDialog = false
                }) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPassphraseDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (confirmDelete) {
        ConfirmDeleteDialog(
            message = if (selectedIds.size == 1) "¿Deseas eliminar este mensaje?"
            else "¿Deseas eliminar ${selectedIds.size} mensajes?",
            onCancel = { confirmDelete = false },
            onAccept = {
                selectedIds.forEach(onDeleteMessage)
                selectedIds = emptySet()
                confirmDelete = false
            }
        )
    }
}

/** Abre la foto reducida y, desde Android 9, con la orientación correcta. */
private fun decodeImage(file: File, maxSide: Int): ImageBitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            val largest = maxOf(info.size.width, info.size.height)
            decoder.setTargetSampleSize(maxOf(1, largest / maxSide))
        }.asImageBitmap()
    } else {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, size)
        val options = BitmapFactory.Options().apply {
            inSampleSize = maxOf(1, maxOf(size.outWidth, size.outHeight) / maxSide)
        }
        BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
    }
}.getOrNull()

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatBubble(
    message: DecryptedMessage,
    isMine: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    loadImage: (Attachment, (File) -> Unit) -> Unit
) {
    val attachment = remember(message.plaintext) { Attachment.parse(message.plaintext) }
    val isImage = attachment?.mime?.startsWith("image/") == true
    var bitmap by remember(message.id) { mutableStateOf<ImageBitmap?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(message.id) {
        if (attachment != null && isImage) {
            loadImage(attachment) { local ->
                scope.launch { bitmap = withContext(Dispatchers.IO) { decodeImage(local, 800) } }
            }
        }
    }

    val timeLabel = remember(message.createdAt) {
        val millis = message.createdAt?.toDate()?.time
        if (millis != null) SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis)) else ""
    }
    val bubbleShape = if (isMine) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    } else {
        RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = bubbleShape,
            color = if (selected) Color(0xFF546E7A) else if (isMine) VaultBubbleOutgoing else VaultBubbleIncoming,
            modifier = Modifier
                .widthIn(max = 300.dp)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongPress
                )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (isImage) {
                    // Tamaño fijo para que la lista no salte mientras carga la foto
                    Box(
                        modifier = Modifier
                            .size(240.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        val loaded = bitmap
                        if (loaded != null) {
                            Image(
                                loaded,
                                contentDescription = "Foto",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            CircularProgressIndicator(color = Color(0xFFEFF4F1))
                        }
                    }
                } else {
                    Text(
                        text = attachment?.let { "📎 ${it.name}\nToca para abrir" } ?: message.plaintext,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color(0xFFEFF4F1)
                    )
                }
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = message.coverCategory,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFAEC4B8)
                    )
                    Text(
                        text = "· $timeLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFAEC4B8)
                    )
                    if (isMine) {
                        Icon(
                            imageVector = Icons.Rounded.DoneAll,
                            contentDescription = "Estado de lectura",
                            tint = if (message.readByPeer) VaultReadBlue else Color(0xFFAEC4B8),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}
