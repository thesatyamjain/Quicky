package app.quicky.mobile.ui.pages

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.quicky.mobile.InterfaceMetrics
import app.quicky.mobile.OtaState
import app.quicky.mobile.R
import app.quicky.mobile.Status
import app.quicky.mobile.UIState
import app.quicky.mobile.extractFileName
import app.quicky.mobile.ui.components.AlertGlyph
import app.quicky.mobile.ui.components.BondingStatusBadge
import app.quicky.mobile.ui.components.FileGlyph
import app.quicky.mobile.ui.components.OpenExternalGlyph
import app.quicky.mobile.ui.components.OtaUpdateBanner
import app.quicky.mobile.ui.components.ThroughputSparklineCard
import app.quicky.mobile.ui.components.formatHistoryBytes
import app.quicky.mobile.ui.components.rememberQuickyPressScale
import app.quicky.mobile.ui.theme.QuickyTheme

@Composable
fun DownloadPage(
    state: UIState,
    metrics: Map<String, InterfaceMetrics>,
    connectedInterfaces: Set<String>,
    disabledInterfaces: Set<String>,
    otaState: OtaState,
    canPostPromoted: Boolean,
    dismissedLiveBanner: Boolean,
    pendingSharedUrl: String?,
    inputUrl: String,
    isEditable: Boolean,
    hasNewCompletedUrl: Boolean,
    speedHistory: List<Float>,
    etaText: String?,
    useMegabits: Boolean,
    onUrlChange: (String) -> Unit,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onReplaceWithShared: () -> Unit,
    onDismissPendingShared: () -> Unit,
    onToggleSpeedUnit: () -> Unit,
    onToggleDownload: () -> Unit,
    onNewDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenFile: () -> Unit,
    onClearError: () -> Unit,
    onUpdateNow: () -> Unit,
    onDismissOta: () -> Unit,
    onEnableLiveNotifications: () -> Unit,
    onDismissLiveBanner: () -> Unit,
    onOpenConnectionsTab: () -> Unit
) {
    val colors = QuickyTheme.colors
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scrollState = rememberScrollState()

    val activeChannelCount = remember(metrics, state.status) {
        if (metrics.isEmpty()) 0
        else if (state.status == Status.DOWNLOADING) {
            metrics.values.count { it.isActive && it.speedBps > 0L }
                .takeIf { it > 0 } ?: metrics.values.count { it.isActive }
        } else {
            metrics.values.count { it.isActive }
        }
    }

    val enabledConnectedCount = remember(connectedInterfaces, disabledInterfaces) {
        connectedInterfaces.count { it !in disabledInterfaces }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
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
        val subtitle = when {
            metrics.isNotEmpty() ->
                "$activeChannelCount of ${metrics.size} ${if (metrics.size == 1) "connection" else "connections"} active"
            state.status == Status.IDLE && connectedInterfaces.isNotEmpty() ->
                "${connectedInterfaces.size} ${if (connectedInterfaces.size == 1) "connection" else "connections"} ready"
            state.status == Status.DOWNLOADING -> "Combining active connections"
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

            BondingStatusBadge(status = state.status)
        }

        AnimatedVisibility(
            visible = otaState is OtaState.Available || otaState is OtaState.Downloading,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            OtaUpdateBanner(
                otaState = otaState,
                onUpdateNow = onUpdateNow,
                onDismiss = onDismissOta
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
                    modifier = Modifier.clickable(onClick = onEnableLiveNotifications)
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
                    modifier = Modifier.clickable(onClick = onDismissLiveBanner)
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

        AnimatedVisibility(
            visible = !pendingSharedUrl.isNullOrBlank(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            pendingSharedUrl?.let { nextUrl ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceCard)
                        .border(0.5.dp, colors.accentPrimary.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "New link shared",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = extractFileName(nextUrl),
                            fontSize = 12.sp,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        color = colors.accentPrimary,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable(onClick = onReplaceWithShared)
                    ) {
                        Text(
                            text = "Replace",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                    Surface(
                        color = colors.surfaceElevated,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable(onClick = onDismissPendingShared)
                    ) {
                        Text(
                            text = "Keep",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        ThroughputSparklineCard(
            status = state.status,
            combinedSpeed = state.totalSpeed,
            progress = state.progress,
            downloadedBytes = state.downloadedBytes,
            totalBytes = state.totalBytes,
            speedHistory = speedHistory,
            etaText = etaText,
            useMegabits = useMegabits,
            combinedSpeedBps = if (state.status == Status.DOWNLOADING) {
                metrics.values.sumOf { it.speedBps }.takeIf { it > 0L }
            } else {
                0L
            },
            onToggleSpeedUnit = onToggleSpeedUnit
        )

        val trimmedUrl = inputUrl.trim()
        val isValidUrl = trimmedUrl.startsWith("http://", ignoreCase = true) ||
            trimmedUrl.startsWith("https://", ignoreCase = true)

        UrlSourceCard(
            inputUrl = inputUrl,
            activeFileName = if (hasNewCompletedUrl) "" else state.fileName,
            previewTotalBytes = if (hasNewCompletedUrl) 0L else state.totalBytes,
            savedLocationLabel = if (state.status == Status.COMPLETED && !hasNewCompletedUrl) state.savedLocationLabel else "",
            isEditable = isEditable,
            showInvalidHint = trimmedUrl.isNotEmpty() && !isValidUrl,
            isResolvingMeta = isEditable && isValidUrl && state.fileName.isBlank(),
            onUrlChange = onUrlChange,
            onPaste = onPaste,
            onClear = onClear,
            onSubmitUrl = { if (isValidUrl) onToggleDownload() }
        )

        val summaryInteraction = remember { MutableInteractionSource() }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .scale(rememberQuickyPressScale(summaryInteraction))
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surfaceCard)
                .let {
                    if (!colors.isDark) it.border(0.5.dp, colors.borderSubtle.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    else it
                }
                .semantics { role = Role.Button }
                .clickable(
                    interactionSource = summaryInteraction,
                    indication = null,
                    onClick = onOpenConnectionsTab
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Connections",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                val summaryText = if (state.status == Status.DOWNLOADING && metrics.isNotEmpty()) {
                    metrics.entries
                        .filter { it.key !in disabledInterfaces && (it.value.isActive || it.value.speedBps > 0L) }
                        .joinToString(" • ") { (key, m) ->
                            val label = when (key) {
                                "WIFI" -> "Wi-Fi"
                                "CELLULAR" -> "Mobile Data"
                                "ETHERNET" -> "Ethernet"
                                "WIFI_2" -> "2nd Wi-Fi"
                                else -> key
                            }
                            val speedStr = if (useMegabits) {
                                "%.1f Mb/s".format((m.speedBps * 8f) / 1_000_000f)
                            } else {
                                "%.1f MB/s".format(m.speedBps / (1024f * 1024f))
                            }
                            "$label $speedStr"
                        }.ifBlank { "Connecting..." }
                } else {
                    val activeNames = connectedInterfaces
                        .filter { it !in disabledInterfaces }
                        .joinToString(" • ") {
                            when (it) {
                                "WIFI" -> "Wi-Fi"
                                "CELLULAR" -> "Mobile Data"
                                "ETHERNET" -> "Ethernet"
                                "WIFI_2" -> "2nd Wi-Fi"
                                else -> it
                            }
                        }
                    if (enabledConnectedCount > 0) activeNames else "No active connections"
                }
                Text(
                    text = summaryText,
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "Manage",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.accentPrimary
            )
        }

        AnimatedVisibility(
            visible = state.errorMessage != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            state.errorMessage?.let { msg ->
                ErrorRecoveryBanner(
                    message = msg,
                    canRetry = inputUrl.isNotBlank(),
                    onRetry = onToggleDownload,
                    onDismiss = onClearError
                )
            }
        }

        ActionControls(
            status = state.status,
            canStart = isValidUrl,
            hasNewCompletedUrl = hasNewCompletedUrl,
            onOpenFile = onOpenFile,
            onToggleDownload = onToggleDownload,
            onNewDownload = onNewDownload,
            onCancelDownload = onCancelDownload
        )
    }
}

@Composable
private fun UrlSourceCard(
    inputUrl: String,
    activeFileName: String,
    previewTotalBytes: Long,
    savedLocationLabel: String,
    isEditable: Boolean,
    showInvalidHint: Boolean,
    isResolvingMeta: Boolean,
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

    if (!isEditable && previewName != null) {
        val hostLabel = remember(inputUrl) {
            runCatching { android.net.Uri.parse(inputUrl.trim()).host.orEmpty() }.getOrDefault("")
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surfaceCard)
                .let {
                    if (!colors.isDark) it.border(0.5.dp, colors.borderSubtle.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    else it
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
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
                    text = previewName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (hostLabel.isNotBlank()) {
                    Text(
                        text = hostLabel,
                        fontSize = 11.sp,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        return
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
            keyboardActions = KeyboardActions(onGo = { onSubmitUrl() }),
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

        if (showInvalidHint) {
            Text(
                text = "Enter a valid http:// or https:// download link",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = colors.accentPaused
            )
        } else if (previewName != null) {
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
                    } else if (previewTotalBytes > 0L) {
                        Text(
                            text = formatHistoryBytes(previewTotalBytes),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textSecondary,
                            maxLines = 1
                        )
                    } else if (isResolvingMeta) {
                        Text(
                            text = "Checking file details...",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textTertiary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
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
                    shape = RoundedCornerShape(50),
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
                shape = RoundedCornerShape(50),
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
                            .scale(rememberQuickyPressScale(openInteraction)),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentActive,
                            contentColor = Color.White
                        )
                    ) {
                        OpenExternalGlyph(tint = Color.White, modifier = Modifier.size(15.dp))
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
                            .scale(rememberQuickyPressScale(newInteraction)),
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
                            .scale(rememberQuickyPressScale(startNewInteraction)),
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
                            .scale(rememberQuickyPressScale(openInteraction)),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.surfaceElevated,
                            contentColor = colors.textPrimary
                        ),
                        border = BorderStroke(1.dp, colors.borderSubtle)
                    ) {
                        OpenExternalGlyph(tint = colors.textPrimary, modifier = Modifier.size(14.dp))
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
                        .scale(rememberQuickyPressScale(primaryInteraction)),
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
                            .scale(rememberQuickyPressScale(cancelInteraction)),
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
