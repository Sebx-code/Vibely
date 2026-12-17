package com.sebxcode.vibely.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*

val LocalReducedMotion = compositionLocalOf { false }
val LocalEnglish = compositionLocalOf { false }
val LocalSwitchLanguage = staticCompositionLocalOf<() -> Unit> { {} }
@Composable fun t(fr: String, en: String) = if (LocalEnglish.current) en else fr

@Composable fun Destination.label() = t(fr, when(this) {
    Destination.Feed -> "Home"
    Destination.Explore, Destination.Discovery -> "Explore"
    Destination.Create -> "Create"
    Destination.Circles -> "Circles"
    Destination.Messages -> "Messages"
    Destination.Profile -> "Profile"
})

@Composable
private fun Modifier.focusRing(shape: Shape): Modifier {
    var focused by remember { mutableStateOf(false) }
    return onFocusChanged { focused = it.isFocused }.then(
        if (focused) Modifier.border(2.dp, MaterialTheme.vibe.focus, shape) else Modifier
    )
}

@Composable
fun VButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = VibeShape.action, colors: ButtonColors? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
    destructive: Boolean = false, content: @Composable RowScope.() -> Unit
) {
    val c = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Button(onClick, modifier.pressMotion(interaction).heightIn(min = 52.dp).focusRing(shape), enabled, shape,
        colors = colors ?: ButtonDefaults.buttonColors(
            containerColor = if (destructive) c.error else c.primary,
            contentColor = if (destructive) c.onError else c.onPrimary,
            disabledContainerColor = c.surfaceContainerHigh, disabledContentColor = c.onSurfaceVariant
        ), elevation = null, interactionSource = interaction, contentPadding = contentPadding, content = content)
}

@Composable
fun VTextButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = VibeShape.action, colors: ButtonColors? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
    destructive: Boolean = false, content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    TextButton(onClick, modifier.pressMotion(interaction).heightIn(min = 48.dp).focusRing(shape), enabled, shape,
        colors = colors ?: ButtonDefaults.textButtonColors(
            contentColor = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.vibe.link,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ), interactionSource = interaction, contentPadding = contentPadding, content = content)
}

@Composable
fun VOutlinedButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = VibeShape.action, colors: ButtonColors? = null,
    border: BorderStroke? = BorderStroke(1.5.dp, MaterialTheme.vibe.raisedField),
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    OutlinedButton(onClick, modifier.pressMotion(interaction).heightIn(min = 48.dp).focusRing(shape), enabled, shape,
        colors = colors ?: ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.vibe.link,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ), border = border, interactionSource = interaction, contentPadding = contentPadding, content = content)
}

@Composable
internal fun VFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val v = MaterialTheme.vibe
    FilterChip(
        selected, onClick, label,
        modifier = Modifier.tabEntry(Unit),
        enabled = enabled, leadingIcon = leadingIcon, shape = CircleShape,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else v.raisedField),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = v.selection, selectedLabelColor = v.onSelection,
            selectedLeadingIconColor = v.onSelection
        )
    )
}

@Composable
fun VField(
    value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, readOnly: Boolean = false,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    label: (@Composable () -> Unit)? = null, placeholder: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null, trailingIcon: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null, isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false, maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1, shape: Shape = VibeShape.field
) {
    OutlinedTextField(value, onValueChange, modifier.heightIn(min = 56.dp),
        enabled = enabled, readOnly = readOnly, textStyle = textStyle,
        label = label, placeholder = placeholder, leadingIcon = leadingIcon, trailingIcon = trailingIcon,
        supportingText = supportingText, isError = isError, visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions, keyboardActions = keyboardActions, singleLine = singleLine,
        maxLines = maxLines, minLines = minLines, shape = shape,
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = MaterialTheme.vibe.raisedField,
            focusedBorderColor = MaterialTheme.vibe.focus, focusedLabelColor = MaterialTheme.vibe.focus
        ))
}

internal fun initials(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when (words.size) {
        0 -> "?"
        1 -> words.first().take(1)
        else -> words.first().take(1) + words.last().take(1)
    }.uppercase()
}

@Composable
fun InitialAvatar(name: String, size: Dp, modifier: Modifier = Modifier) {
    val lime = name.hashCode() and 1 == 1
    val background = if (lime) Color(0xFFE0F9A5) else Color(0xFFEAE5FF)
    val ink = if (lime) Color(0xFF405A00) else Color(0xFF28165F)
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
    Box(modifier.size(size).background(background, CircleShape).clearAndSetSemantics {},
        contentAlignment = Alignment.Center) {
        Text(initials(name), color = ink, style = MaterialTheme.typography.titleMedium,
            fontSize = (size.value * .37f / scale).sp, lineHeight = (size.value * .5f / scale).sp,
            maxLines = 1, textAlign = TextAlign.Center)
    }
}

enum class Tone { Info, Success, Warning, Error }

@Composable
fun Notice(message: String, tone: Tone, icon: String? = null) {
    val v = MaterialTheme.vibe
    val c = MaterialTheme.colorScheme
    val (bg, fg, mark) = when (tone) {
        Tone.Info -> Triple(v.infoContainer, v.onInfo, "info")
        Tone.Success -> Triple(v.successContainer, v.onSuccess, "check")
        Tone.Warning -> Triple(v.warningContainer, v.onWarning, "info")
        Tone.Error -> Triple(c.errorContainer, c.onErrorContainer, "alert")
    }
    Surface(color = bg, contentColor = fg, shape = VibeShape.action,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Glyph(icon ?: mark, fg)
            Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
