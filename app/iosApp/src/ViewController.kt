package org.example.tinder

import androidx.compose.runtime.*
import androidx.compose.ui.window.ComposeUIViewController
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.*

fun ViewController() = ComposeUIViewController {
    var reduced by remember { mutableStateOf(UIAccessibilityIsReduceMotionEnabled()) }
    var contrast by remember { mutableStateOf(UIAccessibilityDarkerSystemColorsEnabled()) }
    DisposableEffect(Unit) {
        val center = NSNotificationCenter.defaultCenter
        val motion = center.addObserverForName(UIAccessibilityReduceMotionStatusDidChangeNotification,
            null, NSOperationQueue.mainQueue) { reduced = UIAccessibilityIsReduceMotionEnabled() }
        val colors = center.addObserverForName(UIAccessibilityDarkerSystemColorsStatusDidChangeNotification,
            null, NSOperationQueue.mainQueue) { contrast = UIAccessibilityDarkerSystemColorsEnabled() }
        onDispose {
            center.removeObserver(motion)
            center.removeObserver(colors)
        }
    }
    VibelyApp(reduceMotion = reduced, highContrast = contrast)
}
