package com.sebxcode.vibely

import androidx.compose.runtime.*
import androidx.compose.ui.window.ComposeUIViewController
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.*
import com.sebxcode.vibely.live.LocalDeviceAlerts

private val alerts = IosAlerts()

fun prepareVibelyAlerts() = alerts.attach()

fun updateVibelyApnsToken(token: String?) = alerts.updateApnsToken(token)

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
    CompositionLocalProvider(LocalDeviceAlerts provides alerts) {
        VibelyApp(reduceMotion = reduced, highContrast = contrast)
    }
}
