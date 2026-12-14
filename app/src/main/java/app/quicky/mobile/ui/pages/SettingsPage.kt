package app.quicky.mobile.ui.pages

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.quicky.mobile.OtaState
import app.quicky.mobile.ui.components.OtaUpdateBanner
import app.quicky.mobile.ui.theme.QuickyTheme

@Composable
fun SettingsPage(
    versionName: String,
    otaState: OtaState,
    canPostPromoted: Boolean,
    onCheckUpdates: () -> Unit,
    onUpdateNow: () -> Unit,
    onDismissOta: () -> Unit,
    onOpenLiveNotificationSettings: () -> Unit
) {
    val colors = QuickyTheme.colors
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = colors.textPrimary,
                letterSpacing = (-0.6).sp
            )
            Text(
                text = "App updates, notifications & storage",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                fontWeight = FontWeight.Medium
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "App Updates",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceCard)
                    .let {
                        if (!colors.isDark) it.border(0.5.dp, colors.borderSubtle.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        else it
                    }
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Quicky v$versionName",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Checks GitHub Releases with SHA-256 verification",
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                }
                val canCheck = otaState !is OtaState.Checking && otaState !is OtaState.Downloading
                Surface(
                    color = colors.accentPrimary,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.clickable(enabled = canCheck, onClick = onCheckUpdates)
                ) {
                    Text(
                        text = if (otaState is OtaState.Checking) "Checking..." else "Check",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }

            if (otaState !is OtaState.Idle) {
                OtaUpdateBanner(
                    otaState = otaState,
                    onUpdateNow = onUpdateNow,
                    onDismiss = onDismissOta
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Live Notifications",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceCard)
                    .let {
                        if (!colors.isDark) it.border(0.5.dp, colors.borderSubtle.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        else it
                    }
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Samsung Now Bar / Live Updates",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = when {
                            Build.VERSION.SDK_INT < 36 ->
                                "Supported natively on Android 16+ (One UI 8). Older versions use standard progress notifications."
                            canPostPromoted -> "Enabled for Quicky."
                            else -> "Disabled in system settings. Enable to show live progress in Now Bar."
                        },
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                }
                if (Build.VERSION.SDK_INT >= 36) {
                    Surface(
                        color = if (canPostPromoted) colors.surfaceElevated else colors.accentPrimary,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable(onClick = onOpenLiveNotificationSettings)
                    ) {
                        Text(
                            text = if (canPostPromoted) "Settings" else "Enable",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (canPostPromoted) colors.textPrimary else Color.White,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Storage",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary
            )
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
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "Save Location",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = "Completed files are saved to Downloads/Quicky (no duplicate copies).",
                    fontSize = 12.sp,
                    color = colors.textSecondary
                )
            }
        }
    }
}
