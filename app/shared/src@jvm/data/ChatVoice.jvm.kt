package com.sebxcode.vibely.data

import androidx.compose.runtime.Composable

@Composable
internal actual fun rememberChatVoiceRecorder(
    onStart: () -> Unit,
    onComplete: (ByteArray) -> Unit,
    onFailure: (VoiceCaptureFailure) -> Unit
): ChatVoiceRecorder? = null

@Composable
internal actual fun rememberChatVoicePlayer(onEnd: () -> Unit, onFailure: () -> Unit): ChatVoicePlayer? = null
