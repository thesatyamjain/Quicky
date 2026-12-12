package app.quicky.mobile.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.core.content.ContextCompat
import app.quicky.mobile.R
import app.quicky.mobile.ScannedWifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.quicky.mobile.DownloadHistoryItem
import app.quicky.mobile.DownloadViewModel
import app.quicky.mobile.InterfaceMetrics
import app.quicky.mobile.OtaState
import app.quicky.mobile.OtaUpdater
import app.quicky.mobile.Status
import app.quicky.mobile.extractFileName
import app.quicky.mobile.ui.components.BondingStatusBadge
import app.quicky.mobile.ui.components.ChannelTelemetryCard
import app.quicky.mobile.ui.components.DataCapSegmentedBar
import app.quicky.mobile.ui.components.ThroughputSparklineCard
import app.quicky.mobile.ui.theme.QuickyTheme
import kotlinx.coroutines.isActive

private const val MAX_SPARKLINE_SAMPLES = 36

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickyScreen(
    viewModel: DownloadViewModel,
    sharedUrl: String? = null,
    onSharedUrlConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val colors = QuickyTheme.colors

    val state by viewModel.uiState.collectAsState()
    val metrics by viewModel.interfaceMetrics.collectAsState()
    val connectedInterfaces by viewModel.connectedInterfaces.collectAsState()
    val disabledInterfaces by viewModel.disabledInterfaces.collectAsState()
    val history by viewModel.history.collectAsState()
    val otaState by viewModel.otaState.collectAsState()

    var inputUrl by remember { mutableStateOf("") }
    var selectedCapMb by remember { mutableStateOf<Long?>(500L) }
    var useMegabits by remember { mutableStateOf(false) }
    var showWifiSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var dismissedLiveBanner by remember { mutableStateOf(false) }
    var canPostPromoted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= 36) {
                context.getSystemService(NotificationManager::class.java)?.canPostPromotedNotifications() == true
            } else {
                true
            }
        )
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && Build.VERSION.SDK_INT >= 36) {
                canPostPromoted = context.getSystemService(NotificationManager::class.java)
                    ?.canPostPromotedNotifications() == true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var wifi2Ssid by remember { mutableStateOf("") }
    var wifi2Pass by remember { mutableStateOf("") }
    var wifi2Message by remember { mutableStateOf<String?>(null) }
    var showWifi2Password by remember { mutableStateOf(false) }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var scannedNetworks by remember { mutableStateOf<List<ScannedWifi>>(emptyList()) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasLocationPermission = granted
        if (granted) {
            scannedNetworks = viewModel.getAvailableWifiNetworks()
        }
    }

    LaunchedEffect(showWifiSheet, hasLocationPermission) {
        if (showWifiSheet && hasLocationPermission) {
            scannedNetworks = viewModel.getAvailableWifiNetworks()
        }
    }

    val speedHistory = remember { mutableStateListOf<Float>() }
    val latestMetrics by rememberUpdatedState(metrics)
    val latestTotalSpeed by rememberUpdatedState(state.totalSpeed)

    LaunchedEffect(state.status) {
        when (state.status) {
            Status.DOWNLOADING -> {
                while (isActive) {
                    val metricMbps = latestMetrics.values.sumOf { it.speedBps } / (1024f * 1024f)
                    val parsedMbps = parseSpeedMbps(latestTotalSpeed)
                    val rawMbps = if (metricMbps > 0f) metricMbps else parsedMbps
                    val prev = speedHistory.lastOrNull() ?: rawMbps
                    val smoothed = prev * 0.45f + rawMbps * 0.55f
                    speedHistory.add(smoothed)
                    if (speedHistory.size > MAX_SPARKLINE_SAMPLES) {
                        speedHistory.removeAt(0)
                    }
                    kotlinx.coroutines.delay(500)
                }
            }
            Status.IDLE -> {
                if (speedHistory.isNotEmpty()) {
                    speedHistory.clear()
                }
            }
            Status.PAUSED, Status.COMPLETED, Status.ERROR -> Unit
        }
    }

    val isEditable = state.status == Status.IDLE ||
        state.status == Status.COMPLETED ||
        state.status == Status.ERROR

    LaunchedEffect(sharedUrl, isEditable) {
        if (!sharedUrl.isNullOrBlank() && isEditable) {
            inputUrl = sharedUrl.trim()
            onSharedUrlConsumed()
        }
    }

    LaunchedEffect(inputUrl, state.status) {
        if (state.status == Status.IDLE || state.status == Status.ERROR) {
            val trimmed = inputUrl.trim()
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                kotlinx.coroutines.delay(250)
                viewModel.prefetchMetadata(trimmed)
            } else {
                viewModel.prefetchMetadata("")
            }
        }
    }

    val activeChannelCount = remember(metrics, state.status) {
        if (metrics.isEmpty()) {
            0
        } else if (state.status == Status.DOWNLOADING) {
            metrics.values.count { it.isActive && it.speedBps > 0L }
                .takeIf { it > 0 } ?: metrics.values.count { it.isActive }
        } else {
            metrics.values.count { it.isActive }
        }
    }

    val etaText = remember(state.status, state.totalBytes, state.downloadedBytes, metrics, state.totalSpeed) {
        if (state.status != Status.DOWNLOADING || state.totalBytes <= state.downloadedBytes) {
            null
        } else {
            val totalBps = metrics.values.sumOf { it.speedBps }.takeIf { it > 0L }
                ?: (parseSpeedMbps(state.totalSpeed) * 1024f * 1024f).toLong()
            if (totalBps > 0L) {
                formatEta((state.totalBytes - state.downloadedBytes) / totalBps)
            } else {
                null
            }
        }
    }

    val scrollState = rememberScrollState()

    Scaffold(
        containerColor = colors.surfaceCanvas,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    })
                }
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            HeaderSection(
                activeChannelCount = activeChannelCount,
                totalChannelCount = metrics.size,
                readyChannelCount = connectedInterfaces.size,
                status = state.status,
                historyCount = history.size,
                onOpenHistory = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showHistorySheet = true
                }
            )

            AnimatedVisibility(
                visible = otaState !is OtaState.Idle,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                OtaUpdateBanner(
                    otaState = otaState,
                    onUpdateNow = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.installUpdate(context)
                    },
                    onDismiss = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.dismissUpdate()
                    }
                )
            }

            if (Build.VERSION.SDK_INT >= 36 && !canPostPromoted && !dismissedLiveBanner) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceCard)
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Enable Live Notifications",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Allow Quicky to show live progress in Samsung Now Bar.",
                            fontSize = 12.sp,
                            color = colors.textSecondary
                        )
                    }
                    Surface(
                        color = colors.accentPrimary,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                data = Uri.parse("package:${context.packageName}")
                            }
                            runCatching { context.startActivity(intent) }.onFailure {
                                val fallback = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                                context.startActivity(fallback)
                            }
                        }
                    ) {
                        Text(
                            text = "Enable",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                    Surface(
                        color = colors.surfaceElevated,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            dismissedLiveBanner = true
                        }
                    ) {
                        Text(
                            text = "Later",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            ThroughputSparklineCard(
                status = state.status,
                combinedSpeed = state.totalSpeed,
                progress = state.progress,
                downloadedBytes = state.downloadedBytes,
                totalBytes = state.totalBytes,
                speedHistory = speedHistory.toList(),
                etaText = etaText,
                useMegabits = useMegabits,
                combinedSpeedBps = if (state.status == Status.DOWNLOADING) {
                    metrics.values.sumOf { it.speedBps }.takeIf { it > 0L }
                } else {
                    0L
                },
                onToggleSpeedUnit = { useMegabits = !useMegabits }
            )

            UrlSourceCard(
                inputUrl = inputUrl,
                activeFileName = state.fileName,
                savedLocationLabel = if (state.status == Status.COMPLETED) state.savedLocationLabel else "",
                isEditable = isEditable,
                onUrlChange = { inputUrl = it },
                onPaste = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    clipboard.getText()?.text?.let { pasted ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        inputUrl = pasted.trim()
                    }
                },
                onClear = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    inputUrl = ""
                },
                onSubmitUrl = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    if (inputUrl.isNotBlank()) {
                        viewModel.toggleDownload(inputUrl, selectedCapMb)
                    }
                }
            )

            NetworkChannelsSection(
                metrics = metrics,
                connectedInterfaces = connectedInterfaces,
                disabledInterfaces = disabledInterfaces,
                selectedCapMb = selectedCapMb,
                useMegabits = useMegabits,
                toggleEnabled = state.status != Status.DOWNLOADING,
                capEnabled = state.status != Status.DOWNLOADING && "CELLULAR" !in disabledInterfaces,
                onToggleInterface = { key ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.toggleInterface(key)
                },
                onCapSelected = { selectedCapMb = it },
                onOpenSecondaryWifi = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    wifi2Message = null
                    showWifiSheet = true
                }
            )

            AnimatedVisibility(
                visible = state.errorMessage != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                ErrorRecoveryBanner(
                    message = state.errorMessage.orEmpty(),
                    canRetry = state.status == Status.ERROR && inputUrl.isNotBlank(),
                    onRetry = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.toggleDownload(inputUrl, selectedCapMb)
                    },
                    onDismiss = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.clearError()
                    }
                )
            }

            val hasNewCompletedUrl = state.status == Status.COMPLETED &&
                inputUrl.isNotBlank() &&
                inputUrl.trim() != state.sourceUrl

            ActionControls(
                status = state.status,
                canStart = inputUrl.isNotBlank(),
                hasNewCompletedUrl = hasNewCompletedUrl,
                onOpenFile = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.openDownloadedFile(context)
                },
                onToggleDownload = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.toggleDownload(inputUrl, selectedCapMb)
                },
                onNewDownload = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    inputUrl = ""
                    viewModel.resetForNewDownload()
                },
                onCancelDownload = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.cancelDownload()
                }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Quicky v${OtaUpdater.currentVersionName(context)}",
                    fontSize = 11.sp,
                    color = colors.textTertiary,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = if (otaState is OtaState.Checking) "Checking..." else "Check for Updates",
                    fontSize = 11.sp,
                    color = colors.accentPrimary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(enabled = otaState !is OtaState.Checking && otaState !is OtaState.Downloading) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.checkForUpdates(manual = true)
                    }
                )
            }
        }
    }

    if (showWifiSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showWifiSheet = false },
            sheetState = sheetState,
            containerColor = colors.surfaceCard,
            contentColor = colors.textPrimary,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            SecondaryWifiSheetContent(
                isDualWifiSupported = viewModel.isDualWifiSupported,
                hasLocationPermission = hasLocationPermission,
                scannedNetworks = scannedNetworks,
                ssid = wifi2Ssid,
                passphrase = wifi2Pass,
                showPassword = showWifi2Password,
                errorMessage = wifi2Message,
                onRequestLocationPermission = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                },
                onRefreshScan = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    scannedNetworks = viewModel.getAvailableWifiNetworks()
                },
                onSelectNetwork = { net ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    wifi2Ssid = net.ssid
                    if (!net.isSecured) {
                        wifi2Pass = ""
                    }
                    wifi2Message = null
                },
                onSsidChange = { wifi2Ssid = it },
                onPassphraseChange = { wifi2Pass = it },
                onToggleShowPassword = { showWifi2Password = !showWifi2Password },
                onConnect = {
                    if (wifi2Ssid.isNotBlank()) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.connectSecondaryWifi(wifi2Ssid.trim(), wifi2Pass) { ok, err ->
                            if (ok) {
                                showWifiSheet = false
                            } else {
                                wifi2Message = err ?: "Unable to connect secondary Wi-Fi"
                            }
                        }
                    }
                },
                onDismiss = { showWifiSheet = false }
            )
        }
    }

    if (showHistorySheet && history.isNotEmpty()) {
        val historySheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            sheetState = historySheetState,
            containerColor = colors.surfaceCard,
            contentColor = colors.textPrimary,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                RecentDownloadsSection(
                    history = history,
                    onOpenItem = { item ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showHistorySheet = false
                        viewModel.openHistoryItem(context, item)
                    },
                    onRemoveItem = { id ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.removeHistoryItem(id)
                    },
                    onClearHistory = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.clearHistory()
                        showHistorySheet = false
                    }
                )
            }
        }
    }
}

@Composable
private fun rememberPressScale(interactionSource: MutableInteractionSource): Float {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "button_press_scale"
    )
    return scale
}

@Composable
private fun HeaderSection(
    activeChannelCount: Int,
    totalChannelCount: Int,
    readyChannelCount: Int,
    status: Status,
    historyCount: Int,
    onOpenHistory: () -> Unit
) {
    val colors = QuickyTheme.colors
    val subtitle = when {
        totalChannelCount > 0 ->
            "$activeChannelCount of $totalChannelCount ${if (totalChannelCount == 1) "connection" else "connections"} active"
        status == Status.IDLE && readyChannelCount > 0 ->
            "$readyChannelCount ${if (readyChannelCount == 1) "connection" else "connections"} ready"
        status == Status.DOWNLOADING -> "Combining active connections"
        else -> "Fast multi-network downloader"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_art),
                contentDescription = "Quicky logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Quicky",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary,
                    letterSpacing = (-0.6).sp
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (historyCount > 0) {
                val historyInteraction = remember { MutableInteractionSource() }
                val historyScale = rememberPressScale(historyInteraction)
                Surface(
                    color = colors.surfaceElevated,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .scale(historyScale)
                        .semantics { role = Role.Button }
                        .clickable(
                            interactionSource = historyInteraction,
                            indication = null,
                            onClick = onOpenHistory
                        )
                ) {
                    Text(
                        text = "History ($historyCount)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
            BondingStatusBadge(status = status)
        }
    }
}

@Composable
private fun UrlSourceCard(
    inputUrl: String,
    activeFileName: String,
    savedLocationLabel: String,
    isEditable: Boolean,
    onUrlChange: (String) -> Unit,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onSubmitUrl: () -> Unit
) {
    val colors = QuickyTheme.colors
    val previewName = remember(inputUrl, activeFileName) {
        when {
            activeFileName.isNotBlank() -> activeFileName
            inputUrl.isNotBlank() -> extractFileName(inputUrl)
            else -> null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceCard)
            .let {
                if (!colors.isDark) it.border(0.5.dp, colors.borderSubtle.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                else it
            }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Download Link",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textSecondary,
            letterSpacing = (-0.1).sp
        )

        OutlinedTextField(
            value = inputUrl,
            onValueChange = onUrlChange,
            placeholder = {
                Text(
                    text = "https://example.com/archive.zip",
                    color = colors.textTertiary,
                    fontSize = 14.sp
                )
            },
            trailingIcon = if (isEditable) {
                {
                    Row(
                        modifier = Modifier.padding(end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (inputUrl.isNotEmpty()) {
                            Surface(
                                color = colors.surfaceCard,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, colors.borderSubtle),
                                modifier = Modifier.clickable(onClick = onClear)
                            ) {
                                Text(
                                    text = "Clear",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Surface(
                            color = colors.accentPrimary.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, colors.accentPrimary.copy(alpha = 0.35f)),
                            modifier = Modifier.clickable(onClick = onPaste)
                        ) {
                            Text(
                                text = "Paste",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accentPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = isEditable,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go
            ),
            keyboardActions = KeyboardActions(
                onGo = { onSubmitUrl() }
            ),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.surfaceElevated,
                unfocusedContainerColor = colors.surfaceElevated,
                disabledContainerColor = colors.surfaceCanvas,
                focusedBorderColor = colors.accentPrimary,
                unfocusedBorderColor = colors.borderSubtle,
                disabledBorderColor = colors.borderSubtle,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                disabledTextColor = colors.textSecondary,
                cursorColor = colors.accentPrimary
            )
        )

        if (previewName != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FileGlyph(
                    tint = colors.accentSecondary,
                    modifier = Modifier.size(14.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = previewName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (savedLocationLabel.isNotBlank()) {
                        Text(
                            text = "Saved to $savedLocationLabel",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.accentActive,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkChannelsSection(
    metrics: Map<String, InterfaceMetrics>,
    connectedInterfaces: Set<String>,
    disabledInterfaces: Set<String>,
    selectedCapMb: Long?,
    useMegabits: Boolean,
    toggleEnabled: Boolean,
    capEnabled: Boolean,
    onToggleInterface: (String) -> Unit,
    onCapSelected: (Long?) -> Unit,
    onOpenSecondaryWifi: () -> Unit
) {
    val colors = QuickyTheme.colors

    val channelKeys = remember(metrics, connectedInterfaces) {
        buildList {
            add("WIFI")
            add("CELLULAR")
            if (metrics.containsKey("ETHERNET") || connectedInterfaces.contains("ETHERNET")) {
                add("ETHERNET")
            }
            if (metrics.containsKey("WIFI_2") || connectedInterfaces.contains("WIFI_2")) {
                add("WIFI_2")
            }
        }
    }

    val totalSpeedBps = remember(metrics) {
        metrics.values.sumOf { it.speedBps }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Connections",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textSecondary,
                    letterSpacing = (-0.1).sp
                )
                if (toggleEnabled) {
                    Text(
                        text = "Tap to turn on/off",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary
                    )
                }
            }

            val wifiPillInteraction = remember { MutableInteractionSource() }
            val wifiPillScale = rememberPressScale(wifiPillInteraction)
            Surface(
                color = colors.surfaceElevated,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .scale(wifiPillScale)
                    .semantics { role = Role.Button }
                    .clickable(
                        interactionSource = wifiPillInteraction,
                        indication = null,
                        onClick = onOpenSecondaryWifi
                    )
            ) {
                Text(
                    text = "+ 2nd Wi-Fi",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            channelKeys.chunked(2).forEach { rowKeys ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowKeys.forEach { key ->
                        val metric = metrics[key]
                        val speedBps = metric?.speedBps ?: 0L
                        val bytesReceived = metric?.bytesReceived ?: 0L
                        val isActive = metric?.isActive ?: connectedInterfaces.contains(key)
                        val activeStreams = metric?.activeStreams ?: 0
                        val shareFraction = if (totalSpeedBps > 0L && speedBps > 0L) {
                            speedBps.toFloat() / totalSpeedBps.toFloat()
                        } else {
                            0f
                        }

                        ChannelTelemetryCard(
                            channelKey = key,
                            speedBps = speedBps,
                            bytesReceived = bytesReceived,
                            isActive = isActive,
                            shareFraction = shareFraction,
                            streams = activeStreams,
                            isSelected = key !in disabledInterfaces,
                            toggleEnabled = toggleEnabled,
                            onToggle = { onToggleInterface(key) },
                            statusNote = metric?.statusNote,
                            useMegabits = useMegabits,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowKeys.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        DataCapSegmentedBar(
            selectedCapMb = selectedCapMb,
            onCapSelected = onCapSelected,
            enabled = capEnabled
        )
    }
}

@Composable
private fun ErrorRecoveryBanner(
    message: String,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = QuickyTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.accentDanger.copy(alpha = 0.12f))
            .border(1.dp, colors.accentDanger.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlertGlyph(
            tint = colors.accentDanger,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = message,
            color = colors.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (canRetry) {
                Surface(
                    color = colors.accentDanger.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, colors.accentDanger.copy(alpha = 0.45f)),
                    modifier = Modifier.clickable(onClick = onRetry)
                ) {
                    Text(
                        text = "Retry",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.accentDanger,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
            Surface(
                color = colors.surfaceElevated,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.clickable(onClick = onDismiss)
            ) {
                Text(
                    text = "Dismiss",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun ActionControls(
    status: Status,
    canStart: Boolean,
    hasNewCompletedUrl: Boolean,
    onOpenFile: () -> Unit,
    onToggleDownload: () -> Unit,
    onNewDownload: () -> Unit,
    onCancelDownload: () -> Unit
) {
    val colors = QuickyTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (status == Status.COMPLETED) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!hasNewCompletedUrl) {
                    val openInteraction = remember { MutableInteractionSource() }
                    val newInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = onOpenFile,
                        interactionSource = openInteraction,
                        modifier = Modifier
                            .weight(1.3f)
                            .height(52.dp)
                            .scale(rememberPressScale(openInteraction)),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentActive,
                            contentColor = Color.White
                        )
                    ) {
                        OpenExternalGlyph(
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Open File",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onNewDownload,
                        interactionSource = newInteraction,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .scale(rememberPressScale(newInteraction)),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.surfaceElevated,
                            contentColor = colors.textPrimary
                        ),
                        border = BorderStroke(1.dp, colors.borderSubtle)
                    ) {
                        Text(
                            text = "New Download",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    val startNewInteraction = remember { MutableInteractionSource() }
                    val openInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = onToggleDownload,
                        interactionSource = startNewInteraction,
                        modifier = Modifier
                            .weight(1.3f)
                            .height(52.dp)
                            .scale(rememberPressScale(startNewInteraction)),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentPrimary,
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            text = "Start New",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenFile,
                        interactionSource = openInteraction,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .scale(rememberPressScale(openInteraction)),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.surfaceElevated,
                            contentColor = colors.textPrimary
                        ),
                        border = BorderStroke(1.dp, colors.borderSubtle)
                    ) {
                        OpenExternalGlyph(
                            tint = colors.textPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Open File",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val primaryLabel = when (status) {
                    Status.DOWNLOADING -> "Pause"
                    Status.PAUSED -> "Resume"
                    Status.ERROR -> "Try Again"
                    Status.IDLE, Status.COMPLETED -> "Download"
                }

                val primaryContainer = when (status) {
                    Status.DOWNLOADING -> colors.accentPaused
                    else -> colors.accentPrimary
                }

                val primaryInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onToggleDownload,
                    interactionSource = primaryInteraction,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .scale(rememberPressScale(primaryInteraction)),
                    shape = RoundedCornerShape(50),
                    enabled = canStart || status == Status.DOWNLOADING || status == Status.PAUSED,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = primaryContainer,
                        contentColor = Color.White,
                        disabledContainerColor = colors.surfaceElevated,
                        disabledContentColor = colors.textTertiary
                    )
                ) {
                    Text(
                        text = primaryLabel,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (status == Status.DOWNLOADING || status == Status.PAUSED) {
                    val cancelInteraction = remember { MutableInteractionSource() }
                    OutlinedButton(
                        onClick = onCancelDownload,
                        interactionSource = cancelInteraction,
                        modifier = Modifier
                            .width(104.dp)
                            .height(52.dp)
                            .scale(rememberPressScale(cancelInteraction)),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentDanger),
                        border = BorderStroke(1.dp, colors.accentDanger.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "Cancel",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SecondaryWifiSheetContent(
    isDualWifiSupported: Boolean,
    hasLocationPermission: Boolean,
    scannedNetworks: List<ScannedWifi>,
    ssid: String,
    passphrase: String,
    showPassword: Boolean,
    errorMessage: String?,
    onRequestLocationPermission: () -> Unit,
    onRefreshScan: () -> Unit,
    onSelectNetwork: (ScannedWifi) -> Unit,
    onSsidChange: (String) -> Unit,
    onPassphraseChange: (String) -> Unit,
    onToggleShowPassword: () -> Unit,
    onConnect: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = QuickyTheme.colors
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val supportAccent = if (isDualWifiSupported) colors.accentActive else colors.accentPaused

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                })
            }
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Connect a 2nd Wi-Fi",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Text(
                text = "Use a second Wi-Fi network alongside your main connection.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(supportAccent.copy(alpha = 0.12f))
                .border(1.dp, supportAccent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Text(
                text = if (isDualWifiSupported) {
                    "Your phone supports using two Wi-Fi networks at once."
                } else {
                    "Your phone doesn't support two Wi-Fi networks at the same time (requires Android 13+)."
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = supportAccent
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AVAILABLE NETWORKS",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textTertiary,
                    letterSpacing = 0.8.sp
                )
                if (hasLocationPermission) {
                    Surface(
                        color = colors.surfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier.clickable(onClick = onRefreshScan)
                    ) {
                        Text(
                            text = "Refresh",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accentPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (!hasLocationPermission) {
                OutlinedButton(
                    onClick = onRequestLocationPermission,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.accentPrimary.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentPrimary)
                ) {
                    Text(
                        text = "Allow Location to Scan Wi-Fi",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else if (scannedNetworks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "No networks found (ensure Location is enabled) — or enter SSID below",
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(12.dp)),
                    contentPadding = PaddingValues(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(scannedNetworks, key = { it.ssid }) { net ->
                        val isSelected = net.ssid == ssid
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isSelected) colors.accentPrimary.copy(alpha = 0.16f)
                                    else Color.Transparent
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) colors.accentPrimary.copy(alpha = 0.5f) else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { onSelectNetwork(net) }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                WifiSignalBarsGlyph(
                                    rssi = net.rssi,
                                    activeColor = if (isSelected) colors.accentPrimary else colors.accentActive,
                                    inactiveColor = colors.borderSubtle,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = net.ssid,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${net.rssi} dBm",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textTertiary
                                )
                                Surface(
                                    color = colors.surfaceCard,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, colors.borderSubtle)
                                ) {
                                    Text(
                                        text = if (net.isSecured) "Lock" else "Open",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (net.isSecured) colors.textSecondary else colors.accentActive,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = ssid,
            onValueChange = onSsidChange,
            label = { Text("Network SSID") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) }
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.surfaceElevated,
                unfocusedContainerColor = colors.surfaceElevated,
                focusedBorderColor = colors.accentPrimary,
                unfocusedBorderColor = colors.borderSubtle,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary
            )
        )

        OutlinedTextField(
            value = passphrase,
            onValueChange = onPassphraseChange,
            label = { Text("WPA2 / WPA3 Password") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                }
            ),
            trailingIcon = {
                Text(
                    text = if (showPassword) "Hide" else "Show",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentPrimary,
                    modifier = Modifier
                        .clickable(onClick = onToggleShowPassword)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.surfaceElevated,
                unfocusedContainerColor = colors.surfaceElevated,
                focusedBorderColor = colors.accentPrimary,
                unfocusedBorderColor = colors.borderSubtle,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary
            )
        )

        if (errorMessage != null) {
            Text(
                text = errorMessage,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = colors.accentDanger
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Text(
                    text = "Close",
                    color = colors.textSecondary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Button(
                onClick = onConnect,
                enabled = ssid.isNotBlank(),
                modifier = Modifier
                    .weight(1.5f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentPrimary,
                    contentColor = Color.White,
                    disabledContainerColor = colors.surfaceElevated,
                    disabledContentColor = colors.textTertiary
                )
            ) {
                Text(
                    text = "Connect Radio",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun WifiSignalBarsGlyph(
    rssi: Int,
    activeColor: Color,
    inactiveColor: Color,
    modifier: Modifier = Modifier
) {
    val activeBars = when {
        rssi >= -55 -> 4
        rssi >= -67 -> 3
        rssi >= -78 -> 2
        else -> 1
    }

    Canvas(modifier = modifier) {
        val barCount = 4
        val gap = size.width * 0.1f
        val barWidth = (size.width - gap * (barCount - 1)) / barCount
        for (i in 0 until barCount) {
            val heightFraction = 0.28f + (i * 0.22f)
            val barHeight = size.height * heightFraction
            val left = i * (barWidth + gap)
            val top = size.height - barHeight
            drawRoundRect(
                color = if (i < activeBars) activeColor else inactiveColor,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth * 0.35f, barWidth * 0.35f)
            )
        }
    }
}

@Composable
private fun FileGlyph(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(w * 0.22f, h * 0.1f)
            lineTo(w * 0.62f, h * 0.1f)
            lineTo(w * 0.82f, h * 0.3f)
            lineTo(w * 0.82f, h * 0.9f)
            lineTo(w * 0.22f, h * 0.9f)
            close()
        }
        drawPath(path = path, color = tint, style = stroke)
        drawLine(
            color = tint,
            start = Offset(w * 0.6f, h * 0.1f),
            end = Offset(w * 0.6f, h * 0.32f),
            strokeWidth = w * 0.1f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.6f, h * 0.32f),
            end = Offset(w * 0.82f, h * 0.32f),
            strokeWidth = w * 0.1f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun AlertGlyph(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.08f, h * 0.08f),
            size = Size(w * 0.84f, h * 0.84f),
            cornerRadius = CornerRadius(w * 0.22f, h * 0.22f),
            style = Stroke(width = w * 0.12f)
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.5f, h * 0.28f),
            end = Offset(w * 0.5f, h * 0.56f),
            strokeWidth = w * 0.13f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = tint,
            radius = w * 0.07f,
            center = Offset(w * 0.5f, h * 0.72f)
        )
    }
}

@Composable
private fun OpenExternalGlyph(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeWidth = w * 0.13f
        val boxPath = Path().apply {
            moveTo(w * 0.45f, h * 0.18f)
            lineTo(w * 0.18f, h * 0.18f)
            lineTo(w * 0.18f, h * 0.82f)
            lineTo(w * 0.82f, h * 0.82f)
            lineTo(w * 0.82f, h * 0.55f)
        }
        drawPath(
            path = boxPath,
            color = tint,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.48f, h * 0.52f),
            end = Offset(w * 0.86f, h * 0.14f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
        val arrowHead = Path().apply {
            moveTo(w * 0.58f, h * 0.14f)
            lineTo(w * 0.86f, h * 0.14f)
            lineTo(w * 0.86f, h * 0.42f)
        }
        drawPath(
            path = arrowHead,
            color = tint,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun RecentDownloadsSection(
    history: List<DownloadHistoryItem>,
    onOpenItem: (DownloadHistoryItem) -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearHistory: () -> Unit
) {
    val colors = QuickyTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Recent Downloads (${history.size})",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                letterSpacing = (-0.2).sp
            )

            Surface(
                color = colors.surfaceElevated,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.clickable(onClick = onClearHistory)
            ) {
                Text(
                    text = "Clear",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            history.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(16.dp))
                        .clickable { onOpenItem(item) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FileGlyph(
                        tint = colors.accentPrimary,
                        modifier = Modifier.size(16.dp)
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = item.fileName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val location = item.savedLocation.ifBlank { "App Downloads" }
                        Text(
                            text = "${formatHistoryBytes(item.totalBytes)} • $location • ${formatRelativeTime(item.timestampMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        color = colors.accentActive.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, colors.accentActive.copy(alpha = 0.35f)),
                        modifier = Modifier.clickable { onOpenItem(item) }
                    ) {
                        Text(
                            text = "Open",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accentActive,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }

                    Surface(
                        color = colors.surfaceCard,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier.clickable { onRemoveItem(item.id) }
                    ) {
                        Text(
                            text = "×",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textTertiary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun parseSpeedMbps(speed: String): Float {
    val numeric = speed.substringBefore(" ").toFloatOrNull() ?: 0f
    return numeric.coerceAtLeast(0f)
}

private fun formatHistoryBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val kb = bytes / 1024f
    val mb = kb / 1024f
    val gb = mb / 1024f
    return when {
        gb >= 1f -> "%.2f GB".format(gb)
        mb >= 1f -> "%.1f MB".format(mb)
        else -> "%.0f KB".format(kb.coerceAtLeast(1f))
    }
}

private fun formatRelativeTime(timestampMs: Long): String {
    val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "Just now"
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        diffSec < 86400L -> "${diffSec / 3600L}h ago"
        else -> "${diffSec / 86400L}d ago"
    }
}

private fun formatEta(seconds: Long): String {
    val clamped = seconds.coerceAtLeast(1L)
    val mins = clamped / 60L
    val secs = clamped % 60L
    return when {
        mins >= 60L -> {
            val hrs = mins / 60L
            val remMins = mins % 60L
            "ETA ${hrs}h ${remMins}m"
        }
        mins > 0L -> "ETA ${mins}m ${secs}s"
        else -> "ETA ${secs}s"
    }
}

@Composable
private fun OtaUpdateBanner(
    otaState: OtaState,
    onUpdateNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = QuickyTheme.colors
    val accent = when (otaState) {
        is OtaState.Available, is OtaState.Downloading -> colors.accentPrimary
        is OtaState.UpToDate -> colors.accentActive
        is OtaState.Error -> colors.accentDanger
        is OtaState.Checking, OtaState.Idle -> colors.textSecondary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceCard)
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (otaState) {
                        is OtaState.Available -> "Update Available • v${otaState.info.latestVersion}"
                        is OtaState.Downloading -> "Downloading Update • ${(otaState.progress * 100).toInt()}%"
                        is OtaState.UpToDate -> "You're on the latest version"
                        is OtaState.Checking -> "Checking GitHub Releases..."
                        is OtaState.Error -> "Update check failed"
                        OtaState.Idle -> ""
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                val subtitle = when (otaState) {
                    is OtaState.Available -> if (otaState.info.apkSize > 0L) {
                        "${formatHistoryBytes(otaState.info.apkSize)} • Ready to install"
                    } else {
                        "New GitHub Release ready"
                    }
                    is OtaState.Error -> otaState.message
                    else -> null
                }
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (otaState is OtaState.Available) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = colors.surfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier.clickable(onClick = onDismiss)
                    ) {
                        Text(
                            text = "Later",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Surface(
                        color = colors.accentPrimary,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable(onClick = onUpdateNow)
                    ) {
                        Text(
                            text = "Update",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            } else if (otaState is OtaState.UpToDate || otaState is OtaState.Error) {
                Text(
                    text = "Dismiss",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textSecondary,
                    modifier = Modifier.clickable(onClick = onDismiss)
                )
            }
        }

        if (otaState is OtaState.Downloading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.surfaceElevated)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(otaState.progress.coerceIn(0f, 1f))
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.accentPrimary)
                )
            }
        }
    }
}
