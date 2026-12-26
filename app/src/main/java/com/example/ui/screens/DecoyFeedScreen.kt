package com.example.ui.screens

import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.DrawerValue
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.keyframes
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import android.Manifest
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ui.QuickReplyStatus
import com.example.BuildConfig
import com.example.R
import com.example.data.CuriousFact
import com.example.data.CuriousFactsCatalog
import com.example.data.UserProfile
import com.example.notifications.DecoyNotificationHelper
import com.example.ui.components.AppUpdateCard
import com.example.ui.components.SecretThumbButton
import com.example.updates.UpdateCheckResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DecoyFeedScreen(
    selectedTab: Int,
    selectedCategory: String,
    featuredFact: CuriousFact,
    selectedFactDetail: CuriousFact?,
    likedFactIds: Set<String>,
    notificationsEnabled: Boolean,
    hasNewCoverBanner: Boolean,
    profile: UserProfile?,
    updateCheckResult: UpdateCheckResult,
    feedbackMessage: String?,
    onSelectTab: (Int) -> Unit,
    onSelectCategory: (String) -> Unit,
    onNextFact: () -> Unit,
    onOpenFactDetail: (CuriousFact) -> Unit,
    onCloseFactDetail: () -> Unit,
    onToggleLike: (String) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onTestNotification: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadAndInstall: (String, String, String, String) -> Unit,
    onInstallReady: (String, String, String, String) -> Unit,
    onDismissBanner: () -> Unit,
    onSecretUnlock: () -> Unit,
    onQuickBusyReply: (Boolean) -> Unit,
    quickReplyStatus: QuickReplyStatus,
    onClearFeedback: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(enabled = selectedTab != 0) {
        onSelectTab(0)
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onToggleNotifications(granted)
        if (granted) {
            onTestNotification()
        }
    }

    // Los avisos van siempre activos; en Android 13+ se pide el permiso al abrir
    val permissionContext = LocalContext.current
    LaunchedEffect(notificationsEnabled) {
        if (!notificationsEnabled) onToggleNotifications(true)
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !DecoyNotificationHelper.hasNotificationPermission(permissionContext)
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(feedbackMessage) {
        if (feedbackMessage != null) {
            snackbarHostState.showSnackbar(feedbackMessage)
            onClearFeedback()
        }
    }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val drawerScope = rememberCoroutineScope()
    BackHandler(enabled = drawerState.isOpen) {
        drawerScope.launch { drawerState.close() }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            ModalDrawerSheet {
                ProfileContent(
                            profile = profile,
                            notificationsEnabled = notificationsEnabled,
                            onToggleNotifications = { enable ->
                                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !DecoyNotificationHelper.hasNotificationPermission(context)
                                ) {
                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onToggleNotifications(enable)
                                }
                            },
                            onTestNotification = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !DecoyNotificationHelper.hasNotificationPermission(context)
                                ) {
                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onTestNotification()
                                }
                            },
                            updateCheckResult = updateCheckResult,
                            onCheckUpdates = onCheckUpdates,
                            onDownloadAndInstall = onDownloadAndInstall,
                            onInstallReady = onInstallReady,
                            onSignOut = onSignOut
                        )
            }
        }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                TodayFeedContent(
                            featuredFact = featuredFact,
                            selectedCategory = selectedCategory,
                            likedFactIds = likedFactIds,
                            hasNewCoverBanner = hasNewCoverBanner,
                            onSelectCategory = onSelectCategory,
                            onNextFact = onNextFact,
                            onOpenDetail = onOpenFactDetail,
                            onToggleLike = onToggleLike,
                            onOpenConfig = { drawerScope.launch { drawerState.open() } },
                            onDismissBanner = onDismissBanner,
                            onSecretUnlock = onSecretUnlock,
                            onQuickBusyReply = onQuickBusyReply,
                            quickReplyStatus = quickReplyStatus
                        )
            }
        }
    }

    if (selectedFactDetail != null) {
        ModalBottomSheet(
            onDismissRequest = onCloseFactDetail,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ) {
            FactDetailSheet(
                fact = selectedFactDetail,
                liked = selectedFactDetail.id in likedFactIds,
                onToggleLike = { onToggleLike(selectedFactDetail.id) },
                onSecretUnlock = {
                    onCloseFactDetail()
                    onSecretUnlock()
                }
            )
        }
    }
}

@Composable
private fun TodayFeedContent(
    featuredFact: CuriousFact,
    selectedCategory: String,
    likedFactIds: Set<String>,
    hasNewCoverBanner: Boolean,
    onSelectCategory: (String) -> Unit,
    onNextFact: () -> Unit,
    onOpenDetail: (CuriousFact) -> Unit,
    onToggleLike: (String) -> Unit,
    onOpenConfig: () -> Unit,
    onDismissBanner: () -> Unit,
    onSecretUnlock: () -> Unit,
    onQuickBusyReply: (Boolean) -> Unit,
    quickReplyStatus: QuickReplyStatus
) {
    // Datos de internet: cambian cada vez y se cargan más al llegar al final
    var feed by remember(selectedCategory) { mutableStateOf<List<CuriousFact>>(emptyList()) }
    var page by remember(selectedCategory) { mutableStateOf(0) }
    var offline by remember(selectedCategory) { mutableStateOf(false) }
    LaunchedEffect(selectedCategory, page) {
        val batch = CuriousFactsCatalog.onlineBatch(selectedCategory)
        feed = (feed + batch).distinctBy { it.id }
        offline = feed.isEmpty()
    }
    val source = if (offline) {
        CuriousFactsCatalog.allFacts.filter { selectedCategory == "Todos" || it.category == selectedCategory }
    } else {
        feed
    }
    val filteredFacts = source.filter { it.id != featuredFact.id }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
    ) {
        AnimatedVisibility(
            visible = hasNewCoverBanner,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            NewFactAlertCard(
                category = featuredFact.category,
                onOpen = { onOpenDetail(featuredFact) },
                onDismiss = onDismissBanner
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "DatoDía",
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Curiosidades para leer en un minuto",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onOpenConfig,
                        modifier = Modifier.testTag("header_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = "Menú",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }

            item {
                FeaturedFactHeroCard(
                    fact = featuredFact,
                    liked = featuredFact.id in likedFactIds,
                    onOpenDetail = { onOpenDetail(featuredFact) },
                    onToggleLike = { onToggleLike(featuredFact.id) },
                    onSecretUnlock = onSecretUnlock,
                    onQuickBusyReply = onQuickBusyReply,
                                quickReplyStatus = quickReplyStatus
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CuriousFactsCatalog.categories.forEach { category ->
                        val selected = category == selectedCategory
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectCategory(category) },
                            label = { Text(category) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("category_chip_${category.lowercase()}")
                        )
                    }
                }
            }

            item {
                Text(
                    text = "Más curiosidades",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            items(filteredFacts, key = { it.id }) { fact ->
                CompactFactCard(
                    fact = fact,
                    liked = fact.id in likedFactIds,
                    onOpenDetail = { onOpenDetail(fact) },
                    onToggleLike = { onToggleLike(fact.id) },
                    onSecretUnlock = onSecretUnlock
                )
            }

            item {
                LaunchedEffect(feed.size) {
                    if (feed.isNotEmpty()) page++
                }
                Text(
                    text = when {
                        offline -> "Sin conexión: mostrando datos guardados"
                        else -> "Cargando más curiosidades…"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun NewFactAlertCard(category: String, onOpen: () -> Unit, onDismiss: () -> Unit) {
    // Reloj propio: se mueve aunque el teléfono tenga las animaciones desactivadas
    var time by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            time = SystemClock.elapsedRealtime()
            delay(16L)
        }
    }
    val angle = (time % 1800L) / 1800f * 360f
    val pulse = 1f + 0.15f * kotlin.math.sin((time % 1000L) / 1000f * 2f * Math.PI.toFloat())
    val ring = time % 1300L
    val swing = if (ring < 900L) {
        35f * (1f - ring / 900f) * kotlin.math.sin(ring / 300f * 2f * Math.PI.toFloat())
    } else {
        0f
    }
    val colors = listOf(
        Color(0xFFFF1744), Color(0xFFFF9100), Color(0xFFFFEA00),
        Color(0xFF00E5FF), Color(0xFFD500F9), Color(0xFFFF1744)
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(20.dp))
            .drawBehind {
                rotate(angle) {
                    drawCircle(brush = Brush.sweepGradient(colors), radius = size.maxDimension)
                }
            }
            .padding(4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF17132B))
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = Color(0xFFFFEA00),
                modifier = Modifier
                    .size(34.dp)
                    .graphicsLayer {
                        // Gira desde arriba, como una campana colgada
                        transformOrigin = TransformOrigin(0.5f, 0.1f)
                        rotationZ = swing
                        scaleX = pulse
                        scaleY = pulse
                    }
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "¡Recibiste un dato curioso!",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "Recomendación destacada de $category",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFD1C4E9)
                )
            }
        }
    }
}

@Composable
private fun factImage(fact: CuriousFact): Any {
    val url = fact.imageUrl ?: return fact.imageRes
    val context = LocalContext.current
    return remember(url) {
        ImageRequest.Builder(context)
            .data(url)
            .addHeader("User-Agent", CuriousFactsCatalog.USER_AGENT)
            .crossfade(true)
            .build()
    }
}

@Composable
private fun FeaturedFactHeroCard(
    fact: CuriousFact,
    liked: Boolean,
    onOpenDetail: () -> Unit,
    onToggleLike: () -> Unit,
    onSecretUnlock: () -> Unit,
    onQuickBusyReply: (Boolean) -> Unit,
    quickReplyStatus: QuickReplyStatus
) {
    val previewPainter = painterResource(fact.imageRes)
    val haptics = LocalHapticFeedback.current
    var lastEmoticonTapMs by remember(fact.id) { mutableStateOf(0L) }
    val emoticonScope = rememberCoroutineScope()
    val currentOnQuickBusyReply by rememberUpdatedState(onQuickBusyReply)

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDetail)
            .testTag("featured_fact_card")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
            ) {
                AsyncImage(
                    model = factImage(fact),
                    contentDescription = fact.title,
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0x991E1B18))
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = fact.category.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xCC1E1B18)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = Color(0xFFFAF7F2),
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "${fact.readMinutes} min",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFAF7F2)
                            )
                        }
                    }
                }
            }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SecretThumbButton(
                        liked = liked,
                        likeCount = fact.baseLikes + if (liked) 1 else 0,
                        onQuickTap = onToggleLike,
                        onSecretHoldCompleted = onSecretUnlock,
                        tagName = "hero_secret_thumb_button"
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(64.dp)
                            .testTag("hero_emoticon_button")
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        val pressStart = SystemClock.elapsedRealtime()
                                        var resetDone = false
                                        val holdJob = emoticonScope.launch {
                                            delay(3000L)
                                            resetDone = true
                                            lastEmoticonTapMs = 0L
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            currentOnQuickBusyReply(true)
                                        }
                                        val released = tryAwaitRelease()
                                        holdJob.cancel()

                                        val now = SystemClock.elapsedRealtime()
                                        if (released && !resetDone && now - pressStart < 450L) {
                                            if (lastEmoticonTapMs != 0L && now - lastEmoticonTapMs <= 450L) {
                                                lastEmoticonTapMs = 0L
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                currentOnQuickBusyReply(false)
                                            } else {
                                                lastEmoticonTapMs = now
                                            }
                                        }
                                    }
                                )
                            }
                    ) {
                        Image(
                            painter = painterResource(
                                when (quickReplyStatus) {
                                    QuickReplyStatus.IDLE -> R.drawable.emo_papiro
                                    QuickReplyStatus.SENT -> R.drawable.emo_esperando
                                    QuickReplyStatus.READ -> R.drawable.emo_leido
                                }
                            ),
                            contentDescription = "Reaccionar",
                            modifier = Modifier.size(52.dp)
                        )
                    }
                }

            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = fact.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = fact.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

            }
        }
    }
}

@Composable
private fun CompactFactCard(
    fact: CuriousFact,
    liked: Boolean,
    onOpenDetail: () -> Unit,
    onToggleLike: () -> Unit,
    onSecretUnlock: () -> Unit
) {
    val previewPainter = painterResource(fact.imageRes)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDetail)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = factImage(fact),
                contentDescription = fact.title,
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = fact.category.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = fact.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start
                ) {
                    SecretThumbButton(
                        liked = liked,
                        likeCount = fact.baseLikes + if (liked) 1 else 0,
                        onQuickTap = onToggleLike,
                        onSecretHoldCompleted = onSecretUnlock,
                        tagName = "thumb_${fact.id}"
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileContent(
    profile: UserProfile?,
    notificationsEnabled: Boolean,
    onToggleNotifications: (Boolean) -> Unit,
    onTestNotification: () -> Unit,
    updateCheckResult: UpdateCheckResult,
    onCheckUpdates: () -> Unit,
    onDownloadAndInstall: (String, String, String, String) -> Unit,
    onInstallReady: (String, String, String, String) -> Unit,
    onSignOut: () -> Unit
) {
    var showGestureHint by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Config",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = (profile?.displayName?.firstOrNull() ?: 'L').uppercase(),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile?.displayName?.ifBlank { "Lector" } ?: "Cargando...",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = profile?.email ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val alertContext = LocalContext.current
                    var soundOn by remember {
                        mutableStateOf(DecoyNotificationHelper.isSoundEnabled(alertContext))
                    }
                    var vibrationOn by remember {
                        mutableStateOf(DecoyNotificationHelper.isVibrationEnabled(alertContext))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Habilitar sonido", style = MaterialTheme.typography.titleSmall)
                        Switch(
                            checked = soundOn,
                            onCheckedChange = {
                                soundOn = it
                                DecoyNotificationHelper.setSoundEnabled(alertContext, it)
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Habilitar vibración", style = MaterialTheme.typography.titleSmall)
                        Switch(
                            checked = vibrationOn,
                            onCheckedChange = {
                                vibrationOn = it
                                DecoyNotificationHelper.setVibrationEnabled(alertContext, it)
                            }
                        )
                    }
                    OutlinedButton(
                        onClick = onTestNotification,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_notification_button")
                    ) {
                        Text("Probar notificación de dato curioso")
                    }
                }
            }
        }

        item {
            AppUpdateCard(
                updateResult = updateCheckResult,
                onCheckUpdates = onCheckUpdates,
                onDownloadAndInstall = onDownloadAndInstall,
                onInstallReady = onInstallReady
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showGestureHint = !showGestureHint }
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HelpOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Ayuda de lectura y gestos",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    AnimatedVisibility(visible = showGestureHint) {
                        Text(
                            text = "Un toque rápido en la manita arriba guarda tu «Me gusta». Mantenerla presionada 2 segundos abre tu modo privado cifrado.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            var confirmSignOut by remember { mutableStateOf(false) }
            if (confirmSignOut) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { confirmSignOut = false },
                    shape = RoundedCornerShape(28.dp),
                    icon = {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.errorContainer)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    },
                    title = { Text("¿Cerrar sesión?") },
                    text = { Text("¿Estás seguro de que quieres cerrar sesión?") },
                    confirmButton = {
                        androidx.compose.material3.Button(
                            onClick = {
                                confirmSignOut = false
                                onSignOut()
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            )
                        ) {
                            Text("Aceptar")
                        }
                    },
                    dismissButton = {
                        OutlinedButton(onClick = { confirmSignOut = false }) {
                            Text("Cancelar")
                        }
                    }
                )
            }
            OutlinedButton(
                onClick = { confirmSignOut = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sign_out_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Cerrar sesión")
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "DatoDía · Versión ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("app_version_label")
                )
            }
        }
    }
}

@Composable
private fun FactDetailSheet(
    fact: CuriousFact,
    liked: Boolean,
    onToggleLike: () -> Unit,
    onSecretUnlock: () -> Unit
) {
    val previewPainter = painterResource(fact.imageRes)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AsyncImage(
            model = factImage(fact),
            contentDescription = fact.title,
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(20.dp))
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SecretThumbButton(
                liked = liked,
                likeCount = fact.baseLikes + if (liked) 1 else 0,
                onQuickTap = onToggleLike,
                onSecretHoldCompleted = onSecretUnlock,
                tagName = "detail_secret_thumb_button"
            )
        }
        Text(
            text = fact.category.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = fact.title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = fact.detail,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
