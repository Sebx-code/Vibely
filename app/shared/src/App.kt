package org.example.tinder

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.text.intl.Locale
import org.example.tinder.live.BackendApp
import org.example.tinder.ui.*
import org.jetbrains.compose.reload.DevelopmentEntryPoint

@Composable
@DevelopmentEntryPoint
fun App() = VibelyApp()

@Composable
fun VibelyApp(reduceMotion: Boolean = false, highContrast: Boolean = false, onThemeChanged: (Boolean) -> Unit = {}) {
    var showSplash by remember { mutableStateOf(true) }
    var dark by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var overrideEnglish by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val english = overrideEnglish ?: (Locale.current.language == "en")
    val isDark = dark ?: isSystemInDarkTheme()
    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]
    val feedback = androidx.compose.ui.platform.LocalHapticFeedback.current
    val reduced = reduceMotion || scale?.scaleFactor == 0f
    LaunchedEffect(isDark) { onThemeChanged(isDark) }
    CompositionLocalProvider(
        LocalEnglish provides english,
        LocalReducedMotion provides reduced,
        LocalSwitchLanguage provides { overrideEnglish = !english }
    ) {
        TinderTheme(isDark, highContrast) {
            Crossfade(targetState = showSplash, animationSpec = tween(if (reduced) 100 else 200), label = "appRoot") { starting ->
                if (starting) SplashScreen(reducedMotion = reduced) { showSplash = false }
                else BackendApp(
                    dark = isDark,
                    themeLabel = when (dark) {
                        null -> t("Système", "System")
                        true -> t("Sombre", "Dark")
                        false -> t("Clair", "Light")
                    },
                    onToggleDark = {
                        feedback.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        dark = when (dark) { null -> false; false -> true; true -> null }
                    },
                    reducedMotion = reduced
                )
            }
        }
    }
}
