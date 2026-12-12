package org.example.tinder.server.dto

import kotlinx.serialization.Serializable

@Serializable
data class MatchResponse(
    val id: String,
    val otherUser: ConversationUserSummary,
    val status: String,
    val createdAt: String
)
