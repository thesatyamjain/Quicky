package app.quicky.mobile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import app.quicky.mobile.ui.QuickyScreen
import app.quicky.mobile.ui.theme.QuickyTheme

class MainActivity : ComponentActivity() {
    private val viewModel: DownloadViewModel by viewModels()
    private val sharedUrlState = mutableStateOf<String?>(null)

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* handled */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        checkPermissions()
        extractSharedUrl(intent)

        setContent {
            QuickyTheme {
                QuickyScreen(
                    viewModel = viewModel,
                    sharedUrl = sharedUrlState.value,
                    onSharedUrlConsumed = { sharedUrlState.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharedUrl(intent)
    }

    private fun extractSharedUrl(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val rawText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (rawText.isEmpty()) return
        val match = Regex("""https?://\S+""").find(rawText)?.value
        sharedUrlState.value = match ?: rawText
    }

    private fun checkPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) 
                != PackageManager.PERMISSION_GRANTED) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
