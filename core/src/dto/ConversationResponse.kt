package com.sebxcode.vibely.server.dto

import kotlinx.serialization.Serializable

@Serializable
data class ConversationResponse(
    val id: String,
    val matchId: String,
    val otherUser: ConversationUserSummary,
    val lastMessage: String?,
    val lastMessageAt: String?
)
