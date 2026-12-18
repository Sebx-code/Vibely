package com.sebxcode.vibely

import android.os.Bundle
import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import com.sebxcode.vibely.live.LocalDeviceAlerts
import android.app.UiModeManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview

class MainActivity : ComponentActivity() {
    private val alerts = AndroidAlerts(this)
    private var highContrast by mutableStateOf(false)

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT >= 34) {
            highContrast = getSystemService(UiModeManager::class.java).contrast > 0f
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == AndroidAlerts.OPEN_INBOX) alerts.openRequested = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) offerExitReport()
        if (savedInstanceState == null && intent.action == AndroidAlerts.OPEN_INBOX) alerts.openRequested = true
        setContent {
            CompositionLocalProvider(LocalDeviceAlerts provides alerts) {
                VibelyApp(highContrast = highContrast) { dark ->
                    val bars = WindowCompat.getInsetsController(window, window.decorView)
                    bars.isAppearanceLightStatusBars = !dark
                    bars.isAppearanceLightNavigationBars = !dark
                }
            }
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
