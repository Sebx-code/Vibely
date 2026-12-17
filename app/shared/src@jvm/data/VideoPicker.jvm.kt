package org.example.tinder.data

import androidx.compose.runtime.Composable

@Composable
actual fun rememberVideoPicker(onResult: (ByteArray?) -> Unit): () -> Unit = {
    onResult(null)
}
