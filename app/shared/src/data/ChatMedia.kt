package com.sebxcode.vibely.data

import com.sebxcode.vibely.api.VOICE_MAX_UPLOAD_BYTES
import kotlin.random.Random
import kotlin.time.Clock

internal enum class ChatMedia(val route: String, val mime: String, val downloadLimit: Int) {
    IMAGE("image", "image/jpeg", 950_000),
    AUDIO("audio", "audio/wav", VOICE_MAX_UPLOAD_BYTES)
}

internal class ChatAttachment(val kind: ChatMedia, val bytes: ByteArray, val mime: String) {
    val key = "${Clock.System.now().toEpochMilliseconds()}-${Random.nextLong().toULong()}"
}
