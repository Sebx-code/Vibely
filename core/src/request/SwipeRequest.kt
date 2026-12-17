package com.sebxcode.vibely.server.request

import kotlinx.serialization.Serializable

@Serializable
data class SwipeRequest(
    val toUserId: String,
    val direction: String    // "LIKE", "DISLIKE", "SUPER_LIKE"
)
