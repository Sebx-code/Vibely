package org.example.tinder

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import org.example.tinder.live.BackendApp
import org.example.tinder.ui.SplashScreen
import org.example.tinder.ui.TinderTheme
import org.jetbrains.compose.reload.DevelopmentEntryPoint

@Composable
@DevelopmentEntryPoint
fun App() {
    var showSplash by remember { mutableStateOf(true) }
    var dark by remember { mutableStateOf(false) }
    TinderTheme(dark) {
        Crossfade(targetState = showSplash, animationSpec = tween(180), label = "appRoot") { starting ->
            if (starting) SplashScreen { showSplash = false }
            else BackendApp(dark = dark, onToggleDark = { dark = !dark })
        }
    }
}
