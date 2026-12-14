package app.quicky.mobile.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.quicky.mobile.InterfaceMetrics
import app.quicky.mobile.ui.components.ChannelTelemetryCard
import app.quicky.mobile.ui.components.DataCapSegmentedBar
import app.quicky.mobile.ui.components.rememberQuickyPressScale
import app.quicky.mobile.ui.theme.QuickyTheme

@Composable
fun ConnectionsPage(
    metrics: Map<String, InterfaceMetrics>,
    connectedInterfaces: Set<String>,
    disabledInterfaces: Set<String>,
    selectedCapMb: Long?,
    useMegabits: Boolean,
    isDualWifiSupported: Boolean,
    toggleEnabled: Boolean,
    capEnabled: Boolean,
    onToggleInterface: (String) -> Unit,
    onCapSelected: (Long?) -> Unit,
    onOpenSecondaryWifi: () -> Unit
) {
    val colors = QuickyTheme.colors
    val scrollState = rememberScrollState()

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

    val enabledCount = channelKeys.count { it !in disabledInterfaces }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Connections",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = colors.textPrimary,
                letterSpacing = (-0.6).sp
            )
            Text(
                text = if (toggleEnabled) {
                    "$enabledCount of ${channelKeys.size} enabled • Tap any card to turn on/off"
                } else {
                    "Live connection speeds during download"
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                fontWeight = FontWeight.Medium
            )
        }

        if (enabledCount == 0 || connectedInterfaces.isEmpty()) {
            val warningText = if (enabledCount == 0) {
                "All connections are turned off. Tap any card below to turn it back on."
            } else {
                "No internet connection detected. Connect to Wi-Fi or turn on mobile data."
            }
            Text(
                text = warningText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = colors.accentPaused,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.accentPaused.copy(alpha = 0.12f))
                    .border(0.5.dp, colors.accentPaused.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            )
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

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Mobile Data Limit",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary
            )
            DataCapSegmentedBar(
                selectedCapMb = selectedCapMb,
                onCapSelected = onCapSelected,
                enabled = capEnabled
            )
            Text(
                text = "Stops using mobile data once this amount is downloaded per file.",
                fontSize = 11.sp,
                color = colors.textTertiary
            )
        }

        val wifiInteraction = remember { MutableInteractionSource() }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .scale(rememberQuickyPressScale(wifiInteraction))
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surfaceCard)
                .let {
                    if (!colors.isDark) it.border(0.5.dp, colors.borderSubtle.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    else it
                }
                .semantics { role = Role.Button }
                .clickable(
                    interactionSource = wifiInteraction,
                    indication = null,
                    onClick = onOpenSecondaryWifi
                )
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "Connect a 2nd Wi-Fi",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = if (isDualWifiSupported) {
                        "Use two Wi-Fi networks at once for extra speed."
                    } else {
                        "Requires Android 13+ hardware support for two Wi-Fi networks."
                    },
                    fontSize = 12.sp,
                    color = colors.textSecondary
                )
            }
            Surface(
                color = colors.accentPrimary,
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    text = if (connectedInterfaces.contains("WIFI_2")) "Connected" else "Connect",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}
