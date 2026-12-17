package com.sebxcode.vibely.api

import kotlinx.serialization.Serializable

@Serializable
data class SendMessageRequest(
    val content: String,
    val clientMessageId: String? = null,
    val messageType: String = "TEXT"
)

@Serializable
data class MessageResponse(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val messageType: String,
    val content: String,
    val sentAt: String,
    val readAt: String? = null,
    val audioDurationMillis: Int? = null
)

@Serializable
data class ConversationResponse(
    val id: String,
    val matchId: String,
    val otherUser: ConversationUserSummary,
    val lastMessage: String?,
    val lastMessageAt: String?,
    val lastMessageType: String? = null
)

@Serializable
data class ConversationUserSummary(
    val uid: String,
    val displayName: String,
    val primaryPhotoPath: String? = null
)
