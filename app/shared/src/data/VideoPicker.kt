package com.sebxcode.vibely.data

import androidx.compose.runtime.Composable

const val MAX_PICKED_VIDEO_BYTES = 10 * 1024 * 1024

@Composable
expect fun rememberVideoPicker(onResult: (ByteArray?) -> Unit): () -> Unit

internal fun isPickedMp4(bytes: ByteArray): Boolean =
    bytes.size in 16..MAX_PICKED_VIDEO_BYTES &&
        bytes[4] == 'f'.code.toByte() &&
        bytes[5] == 't'.code.toByte() &&
        bytes[6] == 'y'.code.toByte() &&
        bytes[7] == 'p'.code.toByte()
