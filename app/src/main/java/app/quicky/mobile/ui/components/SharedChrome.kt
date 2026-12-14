package app.quicky.mobile.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.quicky.mobile.OtaState
import app.quicky.mobile.ui.theme.QuickyTheme

@Composable
fun FileGlyph(tint: Color, modifier: Modifier = Modifier) {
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
fun AlertGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.08f, h * 0.08f),
            size = Size(w * 0.84f, h * 0.84f),
            cornerRadius = CornerRadius(w * 0.22f, w * 0.22f),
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
fun OpenExternalGlyph(tint: Color, modifier: Modifier = Modifier) {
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
fun OtaUpdateBanner(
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
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceCard)
            .border(0.5.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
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
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(0.5.dp, colors.borderSubtle),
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
                        shape = RoundedCornerShape(50),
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

fun formatHistoryBytes(bytes: Long): String {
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

fun formatRelativeTime(timestampMs: Long): String {
    val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "Just now"
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        diffSec < 86400L -> "${diffSec / 3600L}h ago"
        else -> "${diffSec / 86400L}d ago"
    }
}
