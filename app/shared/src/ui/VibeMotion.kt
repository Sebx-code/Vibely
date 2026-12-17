package com.sebxcode.vibely.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.Switch
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

internal val EnterEasing = CubicBezierEasing(.2f, 0f, 0f, 1f)
internal const val QuickFade = 100

@Composable
internal fun Modifier.pressMotion(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val reduced = LocalReducedMotion.current
    val amount = animateFloatAsState(if (pressed) 1f else 0f, tween(QuickFade), label = "press")
    return graphicsLayer {
        if (reduced) alpha = 1f - .12f * amount.value
        else {
            scaleX = 1f - .025f * amount.value
            scaleY = scaleX
        }
    }
}

@Composable
internal fun VSwitch(checked: Boolean, change: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val feedback = LocalHapticFeedback.current
    Switch(checked, {
        feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        change(it)
    }, modifier, enabled = enabled)
}

@Composable
internal fun ErrorFeedback(failures: Int) {
    val feedback = LocalHapticFeedback.current
    LaunchedEffect(failures) {
        if (failures == 0) return@LaunchedEffect
        feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        delay(90)
        feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
}

@Composable
internal fun Modifier.tabEntry(tab: Any): Modifier {
    val reduced = LocalReducedMotion.current
    val opacity = remember(tab) { Animatable(0f) }
    LaunchedEffect(opacity, reduced) {
        opacity.animateTo(1f, tween(if (reduced) QuickFade else 200, easing = EnterEasing))
    }
    return graphicsLayer { alpha = opacity.value }
}

internal val reactionBounce = keyframes<Float> {
    durationMillis = 250
    1f at 0 using EnterEasing
    1.25f at 85 using FastOutSlowInEasing
    .97f at 165 using FastOutSlowInEasing
    1.01f at 212
}

@Composable
internal fun Modifier.reactionMotion(event: Int): Modifier {
    val reduced = LocalReducedMotion.current
    val value = remember { Animatable(1f) }
    LaunchedEffect(event) {
        value.snapTo(1f)
        if (event == 0) return@LaunchedEffect
        if (reduced) {
            value.snapTo(.65f)
            value.animateTo(1f, tween(QuickFade))
        } else {
            value.animateTo(1f, reactionBounce)
        }
    }
    return graphicsLayer {
        if (reduced) alpha = value.value.coerceIn(0f, 1f)
        else { scaleX = value.value; scaleY = value.value }
    }
}

// Capture the event when a keyed row enters composition. Consuming it immediately
// keeps recycling, scrolling and returning to the tab from replaying the animation.
@Composable
internal fun Modifier.postArrival(pending: Boolean, consume: () -> Unit): Modifier {
    val progress = remember { Animatable(if (pending) 0f else 1f) }
    val reduced = LocalReducedMotion.current
    LaunchedEffect(reduced) {
        if (progress.value >= 1f) return@LaunchedEffect
        consume()
        progress.animateTo(1f, tween(if (reduced) QuickFade else 300, easing = EnterEasing))
    }
    return graphicsLayer {
        alpha = progress.value
        if (!reduced) translationY = -32.dp.toPx() * (1f - progress.value)
    }
}

@Composable
internal fun Modifier.circleCelebration(joined: Boolean, consume: () -> Unit): Modifier {
    val reduced = LocalReducedMotion.current
    val progress = remember { Animatable(1f) }
    val currentConsume by rememberUpdatedState(consume)
    // Keep the effect alive after clearing the event in the parent.
    var trigger by remember { mutableIntStateOf(0) }
    LaunchedEffect(joined) {
        if (joined) {
            trigger++
            currentConsume()
        }
    }
    LaunchedEffect(trigger) {
        if (trigger == 0) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(if (reduced) QuickFade else 400, easing = LinearEasing))
    }
    if (reduced) return graphicsLayer { alpha = .65f + .35f * progress.value }
    return drawWithContent {
        drawContent()
        val p = progress.value
        if (p >= 1f) return@drawWithContent
        val center = Offset(size.width - 44.dp.toPx(), 42.dp.toPx())
        val distance = EnterEasing.transform(p)
        repeat(11) { index ->
            val angle = index * 2f * kotlin.math.PI.toFloat() / 11f
            val radius = (8f + distance * (20 + index % 3 * 5)).dp.toPx()
            val offset = Offset(cos(angle) * radius, sin(angle) * radius + p * p * 12.dp.toPx())
            drawCircle(Color(0xFFC5F36B), (2 + index % 2).dp.toPx(), center + offset, alpha = 1f - p * p)
        }
    }
}
