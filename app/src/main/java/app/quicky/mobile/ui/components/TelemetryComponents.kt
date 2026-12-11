package app.quicky.mobile.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.quicky.mobile.Status
import app.quicky.mobile.ui.theme.QuickyTheme
import java.util.Locale

private val TabularStyle = TextStyle(fontFeatureSettings = "tnum")

@Composable
private fun rememberPressScale(interactionSource: MutableInteractionSource): Float {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "press_scale"
    )
    return scale
}

/**
 * Compact status pill with an animated breathing indicator while actively bonding.
 */
@Composable
fun BondingStatusBadge(
    status: Status,
    modifier: Modifier = Modifier
) {
    val colors = QuickyTheme.colors
    val (label, accent) = when (status) {
        Status.IDLE -> "Standby" to colors.textSecondary
        Status.DOWNLOADING -> "Bonding" to colors.accentActive
        Status.PAUSED -> "Paused" to colors.accentPaused
        Status.COMPLETED -> "Complete" to colors.accentPrimary
        Status.ERROR -> "Error" to colors.accentDanger
    }

    val containerColor = if (status == Status.IDLE) {
        colors.surfaceElevated
    } else {
        accent.copy(alpha = 0.14f)
    }
    val borderColor = if (status == Status.IDLE) {
        colors.borderSubtle
    } else {
        accent.copy(alpha = 0.36f)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "bonding_badge_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "badge_alpha"
    )
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "badge_scale"
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier.size(10.dp),
            contentAlignment = Alignment.Center
        ) {
            if (status == Status.DOWNLOADING) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .scale(pulseScale)
                        .alpha(pulseAlpha * 0.45f)
                        .clip(CircleShape)
                        .background(accent)
                )
            }
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
        }

        Text(
            text = label,
            color = if (status == Status.IDLE) colors.textPrimary else accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/**
 * Hero telemetry card displaying combined throughput, completion percentage,
 * byte counters, ETA/status, and a smooth animated Canvas area sparkline.
 */
@Composable
fun ThroughputSparklineCard(
    status: Status,
    combinedSpeed: String,
    progress: Float,
    downloadedBytes: Long,
    totalBytes: Long,
    speedHistory: List<Float>,
    modifier: Modifier = Modifier,
    etaText: String? = null,
    useMegabits: Boolean = false,
    combinedSpeedBps: Long? = null,
    onToggleSpeedUnit: (() -> Unit)? = null
) {
    val colors = QuickyTheme.colors
    val haptic = LocalHapticFeedback.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "hero_progress"
    )

    val accent = when (status) {
        Status.DOWNLOADING -> colors.accentActive
        Status.COMPLETED -> colors.accentPrimary
        Status.PAUSED -> colors.accentPaused
        Status.ERROR -> colors.accentDanger
        Status.IDLE -> colors.accentPrimary
    }

    val statusSubtitle = etaText ?: when (status) {
        Status.IDLE -> "Ready to bond active radios"
        Status.DOWNLOADING -> "Multi-interface stream active"
        Status.PAUSED -> "Transfer paused"
        Status.COMPLETED -> "Transfer verified and saved"
        Status.ERROR -> "Transfer interrupted"
    }

    val infiniteTransition = rememberInfiniteTransition(label = "sparkline_tip_glow")
    val tipGlow by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tip_glow"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceCard)
            .let {
                if (!colors.isDark) it.border(0.5.dp, colors.borderSubtle.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                else it
            }
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            val displayedSpeed = when {
                combinedSpeedBps != null -> formatSpeed(combinedSpeedBps, useMegabits)
                useMegabits -> {
                    val mbPerSec = combinedSpeed.substringBefore(" ").toFloatOrNull() ?: 0f
                    String.format(Locale.US, "%.1f Mb/s", mbPerSec * 8.388608f)
                }
                else -> combinedSpeed.ifBlank { "0.0 MB/s" }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .let {
                        if (onToggleSpeedUnit != null) {
                            it.clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleSpeedUnit()
                            }
                        } else {
                            it
                        }
                    },
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = displayedSpeed,
                    style = TabularStyle,
                    color = colors.textPrimary,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.8).sp,
                    maxLines = 1
                )
                Text(
                    text = statusSubtitle,
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = "${(animatedProgress * 100f).toInt().coerceIn(0, 100)}%",
                style = TabularStyle,
                color = if (status == Status.IDLE) colors.textSecondary else accent,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Smooth Canvas Area Sparkline
        val maxSlots = 36
        val samples = speedHistory.takeLast(maxSlots)
        val targetMax = (samples.maxOrNull() ?: 1f).coerceAtLeast(1f) * 1.15f
        val smoothMaxVal by animateFloatAsState(
            targetValue = targetMax,
            animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
            label = "sparkline_max_y"
        )
        val gridColor = colors.borderSubtle.copy(alpha = 0.65f)
        val idleLineColor = colors.borderSubtle

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
        ) {
            val w = size.width
            val h = size.height
            val padTop = 8.dp.toPx()
            val padBottom = 6.dp.toPx()
            val usableH = (h - padTop - padBottom).coerceAtLeast(1f)

            // Subtle horizontal reference hairlines
            drawLine(
                color = gridColor,
                start = Offset(0f, padTop + usableH * 0.5f),
                end = Offset(w, padTop + usableH * 0.5f),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = gridColor,
                start = Offset(0f, h - padBottom),
                end = Offset(w, h - padBottom),
                strokeWidth = 1.dp.toPx()
            )

            val rawMax = samples.maxOrNull() ?: 0f
            if (samples.size < 2 || rawMax <= 0.001f) {
                drawLine(
                    color = idleLineColor,
                    start = Offset(0f, h - padBottom),
                    end = Offset(w, h - padBottom),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                return@Canvas
            }

            val stepX = w / (maxSlots - 1).coerceAtLeast(1)
            val startX = w - (samples.size - 1) * stepX
            val denom = smoothMaxVal.coerceAtLeast(0.001f)
            val points = samples.mapIndexed { idx, value ->
                val normalized = (value / denom).coerceIn(0f, 1f)
                Offset(
                    x = startX + idx * stepX,
                    y = padTop + usableH * (1f - normalized)
                )
            }

            val linePath = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 1 until points.size) {
                    val prev = points[i - 1]
                    val curr = points[i]
                    val midX = (prev.x + curr.x) * 0.5f
                    cubicTo(
                        midX, prev.y,
                        midX, curr.y,
                        curr.x, curr.y
                    )
                }
            }

            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(points.last().x, h - padBottom)
                lineTo(points.first().x, h - padBottom)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.24f),
                        accent.copy(alpha = 0.02f),
                        Color.Transparent
                    ),
                    startY = padTop,
                    endY = h - padBottom
                )
            )

            drawPath(
                path = linePath,
                color = accent,
                style = Stroke(
                    width = 2.25.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            val tip = points.last()
            if (status == Status.DOWNLOADING) {
                drawCircle(
                    color = accent.copy(alpha = 0.28f * tipGlow),
                    radius = 9.dp.toPx(),
                    center = tip
                )
                drawCircle(
                    color = accent.copy(alpha = 0.55f * tipGlow),
                    radius = 5.5.dp.toPx(),
                    center = tip
                )
            }
            drawCircle(
                color = accent,
                radius = 3.5.dp.toPx(),
                center = tip
            )
        }

        // Progress track + byte telemetry footer
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(colors.surfaceElevated)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(accent)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val totalLabel = if (totalBytes > 0L) formatBytes(totalBytes) else "Unknown"
                Text(
                    text = "${formatBytes(downloadedBytes)} / $totalLabel",
                    style = TabularStyle,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )

                val peakMbps = samples.maxOrNull() ?: 0f
                val peakLabel = if (peakMbps > 0f) {
                    if (useMegabits) {
                        String.format(Locale.US, "Peak %.1f Mb/s", peakMbps * 8.388608f)
                    } else {
                        String.format(Locale.US, "Peak %.1f MB/s", peakMbps)
                    }
                } else {
                    "Peak —"
                }
                Text(
                    text = peakLabel,
                    style = TabularStyle,
                    color = colors.textTertiary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

/**
 * Per-interface telemetry card for Wi-Fi, 5G/Cellular, USB-C Ethernet, or Wi-Fi #2.
 */
@Composable
fun ChannelTelemetryCard(
    channelKey: String,
    speedBps: Long,
    bytesReceived: Long,
    isActive: Boolean,
    shareFraction: Float,
    modifier: Modifier = Modifier,
    streams: Int = 0,
    accentColor: Color? = null,
    isSelected: Boolean = true,
    toggleEnabled: Boolean = false,
    onToggle: (() -> Unit)? = null,
    statusNote: String? = null,
    useMegabits: Boolean = false
) {
    val colors = QuickyTheme.colors
    val kind = resolveChannelKind(channelKey)
    val resolvedAccent = accentColor ?: colors.accentPrimary

    val animatedShare by animateFloatAsState(
        targetValue = shareFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "channel_share"
    )

    val isLive = isSelected && isActive && speedBps > 0L
    val infiniteTransition = rememberInfiniteTransition(label = "channel_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "channel_pulse_alpha"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val pressScale = rememberPressScale(interactionSource)
    val cardModifier = modifier
        .scale(if (onToggle != null) pressScale else 1f)
        .alpha(if (isSelected) 1f else 0.48f)
        .clip(RoundedCornerShape(16.dp))
        .background(colors.surfaceCard)
        .let {
            if (isLive) it.border(0.5.dp, resolvedAccent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            else if (!colors.isDark) it.border(0.5.dp, colors.borderSubtle.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            else it
        }
        .let {
            if (onToggle != null) {
                it.semantics {
                    role = Role.Switch
                    stateDescription = if (isSelected) "Enabled" else "Disabled"
                }.clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    enabled = toggleEnabled,
                    onClick = onToggle
                )
            } else {
                it
            }
        }
        .padding(14.dp)

    Column(
        modifier = cardModifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header: Custom Canvas radio icon, label, stream badge, live pulse dot
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChannelVectorIcon(
                    kind = kind,
                    tint = if (isActive) resolvedAccent else colors.textTertiary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = kind.displayName,
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(colors.surfaceElevated)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${streams}x",
                        style = TabularStyle,
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .alpha(if (isLive) pulseAlpha else 1f)
                        .clip(CircleShape)
                        .background(
                            when {
                                isLive -> resolvedAccent
                                isActive -> colors.textTertiary
                                else -> colors.accentPaused
                            }
                        )
                )
            }
        }

        // Live speed in tabular monospace
        Text(
            text = formatSpeed(speedBps, useMegabits),
            style = TabularStyle,
            fontFamily = FontFamily.Monospace,
            color = if (speedBps > 0L) colors.textPrimary else colors.textSecondary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )

        // Total MB transferred + share percentage + proportional bar
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val streamStatusText = when {
                !isSelected -> "Excluded • ${formatBytes(bytesReceived)}"
                !isActive && streams == 0 && !statusNote.isNullOrBlank() -> statusNote
                !isActive && streams == 0 -> "Standby • ${formatBytes(bytesReceived)}"
                else -> "$streams ${if (streams == 1) "stream" else "streams"} • ${formatBytes(bytesReceived)}"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = streamStatusText,
                    style = TabularStyle,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 4.dp)
                )
                Text(
                    text = "${(animatedShare * 100f).toInt()}%",
                    style = TabularStyle,
                    color = colors.textTertiary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.surfaceElevated)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedShare)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(2.dp))
                        .background(resolvedAccent)
                )
            }
        }
    }
}

/**
 * 5G/Cellular data cap segmented selector with haptic feedback on selection.
 */
@Composable
fun DataCapSegmentedBar(
    selectedCapMb: Long?,
    onCapSelected: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = QuickyTheme.colors
    val haptic = LocalHapticFeedback.current
    val options: List<Pair<Long?, String>> = listOf(
        250L to "250 MB",
        500L to "500 MB",
        1024L to "1 GB",
        null to "No Cap"
    )

    val trackColor = if (colors.isDark) colors.surfaceCard else colors.surfaceElevated
    val selectedFill = if (colors.isDark) Color(0xFF3A3A3C) else Color.White

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(trackColor)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEach { (capMb, label) ->
            val isSelected = selectedCapMb == capMb
            val interactionSource = remember { MutableInteractionSource() }
            val pressScale = rememberPressScale(interactionSource)
            val bgColor by animateColorAsState(
                targetValue = if (isSelected) selectedFill else Color.Transparent,
                animationSpec = tween(durationMillis = 180),
                label = "cap_bg"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .scale(pressScale)
                    .clip(RoundedCornerShape(50))
                    .background(bgColor)
                    .semantics {
                        role = Role.Tab
                        stateDescription = if (isSelected) "Selected" else "Not selected"
                    }
                    .clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        enabled = enabled
                    ) {
                        if (!isSelected) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCapSelected(capMb)
                        }
                    }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = TabularStyle,
                    color = when {
                        !enabled -> colors.textTertiary
                        isSelected -> colors.textPrimary
                        else -> colors.textSecondary
                    },
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

private enum class ChannelKind(val displayName: String) {
    WIFI("Wi-Fi"),
    CELLULAR("5G / Cellular"),
    ETHERNET("USB-C Ethernet"),
    WIFI_2("Wi-Fi #2")
}

private fun resolveChannelKind(key: String): ChannelKind = when (key.uppercase(Locale.US)) {
    "WIFI", "WI-FI" -> ChannelKind.WIFI
    "CELLULAR", "5G", "5G/CELLULAR", "5G / CELLULAR" -> ChannelKind.CELLULAR
    "ETHERNET", "USB-C ETHERNET" -> ChannelKind.ETHERNET
    "WIFI_2", "WI-FI #2", "WIFI #2" -> ChannelKind.WIFI_2
    else -> ChannelKind.WIFI
}

@Composable
private fun ChannelVectorIcon(
    kind: ChannelKind,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.6.dp.toPx()

        when (kind) {
            ChannelKind.WIFI, ChannelKind.WIFI_2 -> {
                val center = Offset(w * 0.5f, h * 0.82f)
                drawCircle(color = tint, radius = 1.4.dp.toPx(), center = center)
                listOf(0.38f, 0.64f, 0.90f).forEach { factor ->
                    val r = w * 0.5f * factor
                    drawArc(
                        color = tint,
                        startAngle = 225f,
                        sweepAngle = 90f,
                        useCenter = false,
                        topLeft = Offset(center.x - r, center.y - r),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
                if (kind == ChannelKind.WIFI_2) {
                    drawCircle(
                        color = tint,
                        radius = 2.dp.toPx(),
                        center = Offset(w * 0.86f, h * 0.2f)
                    )
                }
            }

            ChannelKind.CELLULAR -> {
                val barWidth = w * 0.16f
                val gap = (w - barWidth * 4f) / 3f
                val heights = listOf(0.28f, 0.48f, 0.70f, 0.92f)
                heights.forEachIndexed { idx, frac ->
                    val bh = h * frac
                    val x = idx * (barWidth + gap)
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(x, h - bh),
                        size = Size(barWidth, bh),
                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                    )
                }
            }

            ChannelKind.ETHERNET -> {
                val inset = stroke * 0.5f
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(inset, h * 0.18f),
                    size = Size(w - stroke, h * 0.64f),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    style = Stroke(width = stroke)
                )
                val pinY1 = h * 0.24f
                val pinY2 = h * 0.44f
                listOf(0.32f, 0.50f, 0.68f).forEach { px ->
                    drawLine(
                        color = tint,
                        start = Offset(w * px, pinY1),
                        end = Offset(w * px, pinY2),
                        strokeWidth = 1.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.1f MB", mb)
    }
}

private fun formatSpeed(bps: Long, useMegabits: Boolean = false): String {
    val safeBps = bps.coerceAtLeast(0L)
    return if (useMegabits) {
        String.format(Locale.US, "%.1f Mb/s", (safeBps * 8f) / 1_000_000f)
    } else {
        String.format(Locale.US, "%.1f MB/s", safeBps / (1024f * 1024f))
    }
}
