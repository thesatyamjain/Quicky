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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.quicky.mobile.DownloadViewModel
import app.quicky.mobile.OtaUpdater
import app.quicky.mobile.ScannedWifi
import app.quicky.mobile.Status
import app.quicky.mobile.ui.components.ConnectionsTabIcon
import app.quicky.mobile.ui.components.DownloadTabIcon
import app.quicky.mobile.ui.components.HistoryTabIcon
import app.quicky.mobile.ui.components.SettingsTabIcon
import app.quicky.mobile.ui.components.rememberQuickyPressScale
import app.quicky.mobile.ui.pages.ConnectionsPage
import app.quicky.mobile.ui.pages.DownloadPage
import app.quicky.mobile.ui.pages.HistoryPage
import app.quicky.mobile.ui.pages.SettingsPage
import app.quicky.mobile.ui.theme.QuickyTheme
import kotlinx.coroutines.isActive

private const val MAX_SPARKLINE_SAMPLES = 36

private enum class QuickyTab(val label: String) {
    DOWNLOAD("Download"),
    CONNECTIONS("Connections"),
    HISTORY("History"),
    SETTINGS("Settings")
}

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

    var currentTab by rememberSaveable { mutableStateOf(QuickyTab.DOWNLOAD) }
    val saveableStateHolder = rememberSaveableStateHolder()

    var inputUrl by rememberSaveable { mutableStateOf("") }
    var pendingSharedUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedCapMb by rememberSaveable { mutableStateOf<Long?>(500L) }
    var useMegabits by rememberSaveable { mutableStateOf(false) }
    var showWifiSheet by remember { mutableStateOf(false) }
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
    var isConnectingWifi2 by remember { mutableStateOf(false) }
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
                    val rawMbps = maxOf(metricMbps, parsedMbps)
                    val prev = speedHistory.lastOrNull() ?: rawMbps
                    val smoothed = prev * 0.45f + rawMbps * 0.55f
                    speedHistory.add(smoothed)
                    if (speedHistory.size > MAX_SPARKLINE_SAMPLES) {
                        speedHistory.removeAt(0)
                    }
                    kotlinx.coroutines.delay(500L)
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
        if (!sharedUrl.isNullOrBlank()) {
            currentTab = QuickyTab.DOWNLOAD
            val trimmed = sharedUrl.trim()
            if (isEditable) {
                if ((state.status == Status.COMPLETED || state.status == Status.ERROR) &&
                    trimmed != state.sourceUrl.trim()
                ) {
                    viewModel.resetForNewDownload()
                }
                pendingSharedUrl = null
                inputUrl = trimmed
                viewModel.prefetchMetadata(trimmed)
                onSharedUrlConsumed()
            } else {
                pendingSharedUrl = trimmed
                onSharedUrlConsumed()
            }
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

    val hasNewCompletedUrl = state.status == Status.COMPLETED &&
        inputUrl.trim().isNotBlank() &&
        inputUrl.trim() != state.sourceUrl.trim()

    val openLiveNotificationSettings = {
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
        Unit
    }

    Scaffold(
        containerColor = colors.surfaceCanvas,
        contentWindowInsets = WindowInsets.statusBars,
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.surfaceCard.copy(alpha = 0.96f),
                    shadowElevation = 12.dp,
                    border = BorderStroke(0.5.dp, colors.borderSubtle.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        QuickyTab.entries.forEach { tab ->
                            val isSelected = currentTab == tab
                            val tint = if (isSelected) colors.accentPrimary else colors.textSecondary
                            val itemInteraction = remember { MutableInteractionSource() }
                            val itemScale = rememberQuickyPressScale(itemInteraction)

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .scale(itemScale)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (isSelected) colors.accentPrimary.copy(alpha = 0.14f)
                                        else Color.Transparent
                                    )
                                    .semantics {
                                        role = Role.Tab
                                        selected = isSelected
                                    }
                                    .clickable(
                                        interactionSource = itemInteraction,
                                        indication = null
                                    ) {
                                        if (currentTab != tab) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            currentTab = tab
                                        }
                                    }
                                    .padding(vertical = 7.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                val iconContent: @Composable () -> Unit = {
                                    when (tab) {
                                        QuickyTab.DOWNLOAD -> DownloadTabIcon(tint, Modifier.size(20.dp))
                                        QuickyTab.CONNECTIONS -> ConnectionsTabIcon(tint, Modifier.size(20.dp))
                                        QuickyTab.HISTORY -> HistoryTabIcon(tint, Modifier.size(20.dp))
                                        QuickyTab.SETTINGS -> SettingsTabIcon(tint, Modifier.size(20.dp))
                                    }
                                }
                                if (tab == QuickyTab.HISTORY && history.isNotEmpty()) {
                                    BadgedBox(
                                        badge = {
                                            Badge(
                                                containerColor = colors.accentPrimary,
                                                contentColor = Color.White
                                            ) {
                                                Text(
                                                    text = if (history.size > 99) "99+" else history.size.toString(),
                                                    fontSize = 9.sp
                                                )
                                            }
                                        }
                                    ) {
                                        iconContent()
                                    }
                                } else {
                                    iconContent()
                                }
                                Text(
                                    text = tab.label,
                                    fontSize = 10.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = tint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            saveableStateHolder.SaveableStateProvider(currentTab.name) {
                when (currentTab) {
                    QuickyTab.DOWNLOAD -> DownloadPage(
                        state = state,
                        metrics = metrics,
                        connectedInterfaces = connectedInterfaces,
                        disabledInterfaces = disabledInterfaces,
                        otaState = otaState,
                        canPostPromoted = canPostPromoted,
                        dismissedLiveBanner = dismissedLiveBanner,
                        pendingSharedUrl = pendingSharedUrl,
                        inputUrl = inputUrl,
                        isEditable = isEditable,
                        hasNewCompletedUrl = hasNewCompletedUrl,
                        speedHistory = speedHistory.toList(),
                        etaText = etaText,
                        useMegabits = useMegabits,
                        onUrlChange = {
                            if (state.status == Status.COMPLETED &&
                                it.trim().startsWith("http", ignoreCase = true) &&
                                it.trim() != state.sourceUrl.trim()
                            ) {
                                viewModel.resetForNewDownload()
                            } else if (state.errorMessage != null) {
                                viewModel.clearError()
                            }
                            inputUrl = it
                        },
                        onPaste = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            clipboard.getText()?.text?.let { pasted ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val trimmed = pasted.trim()
                                if (state.status == Status.COMPLETED && trimmed != state.sourceUrl.trim()) {
                                    viewModel.resetForNewDownload()
                                } else if (state.errorMessage != null) {
                                    viewModel.clearError()
                                }
                                inputUrl = trimmed
                                viewModel.prefetchMetadata(trimmed)
                            }
                        },
                        onClear = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (state.errorMessage != null) viewModel.clearError()
                            inputUrl = ""
                        },
                        onReplaceWithShared = {
                            pendingSharedUrl?.let { nextUrl ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.cancelDownload()
                                viewModel.resetForNewDownload()
                                inputUrl = nextUrl
                                pendingSharedUrl = null
                                viewModel.toggleDownload(nextUrl, selectedCapMb)
                            }
                        },
                        onDismissPendingShared = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            pendingSharedUrl = null
                        },
                        onToggleSpeedUnit = { useMegabits = !useMegabits },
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
                        },
                        onOpenFile = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.openDownloadedFile(context)
                        },
                        onClearError = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.clearError()
                        },
                        onUpdateNow = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.installUpdate(context)
                        },
                        onDismissOta = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.dismissUpdate()
                        },
                        onEnableLiveNotifications = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            openLiveNotificationSettings()
                        },
                        onDismissLiveBanner = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            dismissedLiveBanner = true
                        },
                        onOpenConnectionsTab = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentTab = QuickyTab.CONNECTIONS
                        }
                    )

                    QuickyTab.CONNECTIONS -> ConnectionsPage(
                        metrics = metrics,
                        connectedInterfaces = connectedInterfaces,
                        disabledInterfaces = disabledInterfaces,
                        selectedCapMb = selectedCapMb,
                        useMegabits = useMegabits,
                        isDualWifiSupported = viewModel.isDualWifiSupported,
                        toggleEnabled = state.status != Status.DOWNLOADING,
                        capEnabled = state.status != Status.DOWNLOADING && "CELLULAR" !in disabledInterfaces,
                        onToggleInterface = { key ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleInterface(key)
                        },
                        onCapSelected = { cap -> selectedCapMb = cap },
                        onOpenSecondaryWifi = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            wifi2Message = null
                            showWifiSheet = true
                        }
                    )

                    QuickyTab.HISTORY -> HistoryPage(
                        history = history,
                        onOpenItem = { item ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.openHistoryItem(context, item)
                        },
                        onRemoveItem = { id ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.removeHistoryItem(id)
                        },
                        onClearHistory = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.clearHistory()
                        }
                    )

                    QuickyTab.SETTINGS -> SettingsPage(
                        versionName = OtaUpdater.currentVersionName(context),
                        otaState = otaState,
                        canPostPromoted = canPostPromoted,
                        onCheckUpdates = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.checkForUpdates(manual = true)
                        },
                        onUpdateNow = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.installUpdate(context)
                        },
                        onDismissOta = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.dismissUpdate()
                        },
                        onOpenLiveNotificationSettings = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            openLiveNotificationSettings()
                        }
                    )
                }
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
                isConnecting = isConnectingWifi2,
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
                    if (wifi2Ssid.isNotBlank() && !isConnectingWifi2) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        isConnectingWifi2 = true
                        wifi2Message = null
                        viewModel.connectSecondaryWifi(wifi2Ssid.trim(), wifi2Pass) { ok, err ->
                            isConnectingWifi2 = false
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
}

@Composable
private fun SecondaryWifiSheetContent(
    isDualWifiSupported: Boolean,
    hasLocationPermission: Boolean,
    scannedNetworks: List<ScannedWifi>,
    ssid: String,
    passphrase: String,
    showPassword: Boolean,
    isConnecting: Boolean,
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
                    text = "Available Networks",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textSecondary
                )
                if (hasLocationPermission) {
                    Surface(
                        color = colors.surfaceElevated,
                        shape = RoundedCornerShape(50),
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
                enabled = ssid.isNotBlank() && !isConnecting,
                modifier = Modifier
                    .weight(1.5f)
                    .height(48.dp),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentPrimary,
                    contentColor = Color.White,
                    disabledContainerColor = colors.surfaceElevated,
                    disabledContentColor = colors.textTertiary
                )
            ) {
                Text(
                    text = if (isConnecting) "Connecting..." else "Connect",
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

private fun parseSpeedMbps(speed: String): Float {
    val numeric = speed.substringBefore(" ").toFloatOrNull() ?: 0f
    return numeric.coerceAtLeast(0f)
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
