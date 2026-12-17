package com.sebxcode.vibely.data

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
expect fun VideoPlayer(bytes: ByteArray, modifier: Modifier)

@Composable
internal fun VideoPlayerPlaceholder(
    modifier: Modifier,
    message: String,
    onPlay: (() -> Unit)? = null,
) {
    Box(modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        if (onPlay == null) {
            Text(message)
        } else {
            OutlinedButton(onClick = onPlay) {
                Text(message)
            }
        }
    }
}
