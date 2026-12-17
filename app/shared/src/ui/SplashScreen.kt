package com.sebxcode.vibely.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.dp

@Composable
fun SplashScreen(reducedMotion: Boolean = false, onFinished: () -> Unit) {
    LaunchedEffect(Unit) {
        if (!reducedMotion) delay(180)
        onFinished()
    }
    Box(
        Modifier.fillMaxSize().background(VibelyColors.Primary).safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        Glyph("brand", VibelyColors.Primary, Modifier.size(96.dp))
    }
}
