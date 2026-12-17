package com.sebxcode.vibely.api

import kotlinx.serialization.Serializable

@Serializable
data class SwipeRequest(
    val toUserId: String,
    val direction: String    // "LIKE", "DISLIKE", "SUPER_LIKE"
)

@Serializable
data class SwipeResponse(
    val swipeId: String,
    val matched: Boolean,
    val matchId: String? = null
)
