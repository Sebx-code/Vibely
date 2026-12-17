package com.sebxcode.vibely.data

import androidx.compose.runtime.Composable

internal enum class VoiceCaptureFailure { PERMISSION, RECORDING, TOO_SHORT }

internal interface ChatVoiceRecorder {
    fun start()
    fun finish()
    fun cancel()
}

@Composable
internal expect fun rememberChatVoiceRecorder(
    onStart: () -> Unit,
    onComplete: (ByteArray) -> Unit,
    onFailure: (VoiceCaptureFailure) -> Unit
): ChatVoiceRecorder?

internal interface ChatVoicePlayer {
    fun play(bytes: ByteArray)
    fun stop()
}

@Composable
internal expect fun rememberChatVoicePlayer(onEnd: () -> Unit, onFailure: () -> Unit): ChatVoicePlayer?
