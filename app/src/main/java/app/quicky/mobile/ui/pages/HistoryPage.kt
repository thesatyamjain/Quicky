package app.quicky.mobile.ui.pages

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.quicky.mobile.DownloadHistoryItem
import app.quicky.mobile.ui.components.FileGlyph
import app.quicky.mobile.ui.components.HistoryTabIcon
import app.quicky.mobile.ui.components.formatHistoryBytes
import app.quicky.mobile.ui.components.formatRelativeTime
import app.quicky.mobile.ui.theme.QuickyTheme

@Composable
fun HistoryPage(
    history: List<DownloadHistoryItem>,
    onOpenItem: (DownloadHistoryItem) -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearHistory: () -> Unit
) {
    val colors = QuickyTheme.colors
    var showClearDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .padding(top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "History",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary,
                    letterSpacing = (-0.6).sp
                )
                Text(
                    text = if (history.isEmpty()) "No completed downloads"
                    else "${history.size} ${if (history.size == 1) "file" else "files"} downloaded",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    fontWeight = FontWeight.Medium
                )
            }

            if (history.isNotEmpty()) {
                Surface(
                    color = colors.surfaceElevated,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(0.5.dp, colors.borderSubtle),
                    modifier = Modifier.clickable { showClearDialog = true }
                ) {
                    Text(
                        text = "Clear All",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        if (history.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HistoryTabIcon(
                        tint = colors.textTertiary,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = "No downloads yet",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Completed downloads will appear here.",
                        fontSize = 13.sp,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(history, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.surfaceCard)
                            .let {
                                if (!colors.isDark) it.border(0.5.dp, colors.borderSubtle.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                else it
                            }
                            .clickable { onOpenItem(item) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FileGlyph(
                            tint = colors.accentPrimary,
                            modifier = Modifier.size(18.dp)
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
                            val location = item.savedLocation.ifBlank { "Downloads/Quicky" }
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
                            border = BorderStroke(0.5.dp, colors.accentActive.copy(alpha = 0.35f)),
                            modifier = Modifier.clickable { onOpenItem(item) }
                        ) {
                            Text(
                                text = "Open",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accentActive,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }

                        Surface(
                            color = colors.surfaceElevated,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.clickable { onRemoveItem(item.id) }
                        ) {
                            Text(
                                text = "×",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textTertiary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = colors.surfaceCard,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = {
                Text(
                    text = "Clear history?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "This removes all ${history.size} items from your history list. Downloaded files on your device won't be deleted."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearHistory()
                    }
                ) {
                    Text(
                        text = "Clear All",
                        color = colors.accentDanger,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(
                        text = "Cancel",
                        color = colors.textSecondary
                    )
                }
            }
        )
    }
}
