package com.sebxcode.vibely.server.dto

import kotlinx.serialization.Serializable

@Serializable
data class MessageResponse(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val messageType: String,
    val content: String,
    val sentAt: String,
    val readAt: String? = null
)
