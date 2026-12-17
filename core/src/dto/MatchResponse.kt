package com.sebxcode.vibely.server.dto

import kotlinx.serialization.Serializable

@Serializable
data class MatchResponse(
    val id: String,
    val otherUser: ConversationUserSummary,
    val status: String,
    val createdAt: String
)
