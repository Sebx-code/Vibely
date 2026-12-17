package com.sebxcode.vibely.api

import kotlinx.serialization.Serializable

@Serializable
data class MatchResponse(
    val id: String,
    val otherUser: ConversationUserSummary,
    val status: String,
    val createdAt: String
)

@Serializable
data class BlockRequest(
    val blockedId: String
)

@Serializable
data class ReportRequest(
    val reportedId: String,
    val reason: String,
    val details: String? = null
)

@Serializable
data class SubscriptionResponse(
    val userId: String,
    val plan: String,
    val status: String,
    val expiresAt: String? = null
)

@Serializable
data class ApiError(
    val error: String,
    val message: String
)

@Serializable
data class ApiSuccess(
    val message: String
)
