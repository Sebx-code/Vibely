package org.example.tinder

import android.os.Bundle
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
    private var highContrast by mutableStateOf(false)

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT >= 34) {
            highContrast = getSystemService(UiModeManager::class.java).contrast > 0f
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            VibelyApp(highContrast = highContrast) { dark ->
                val bars = WindowCompat.getInsetsController(window, window.decorView)
                bars.isAppearanceLightStatusBars = !dark
                bars.isAppearanceLightNavigationBars = !dark
            }
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
