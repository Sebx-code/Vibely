package com.sebxcode.vibely.server.request

import kotlinx.serialization.Serializable

@Serializable
data class SendMessageRequest(
    val content: String,
    val clientMessageId: String? = null,
    val messageType: String = "TEXT"  // "TEXT" or "IMAGE"
)
