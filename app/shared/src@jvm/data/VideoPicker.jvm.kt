package com.sebxcode.vibely.data

import androidx.compose.runtime.Composable

@Composable
actual fun rememberVideoPicker(onResult: (ByteArray?) -> Unit): () -> Unit = {
    onResult(null)
}
