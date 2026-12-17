package com.sebxcode.vibely.server.dto

import kotlinx.serialization.Serializable

@Serializable
data class SubscriptionResponse(
    val userId: String,
    val plan: String,
    val status: String,
    val expiresAt: String? = null
)
