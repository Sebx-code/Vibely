package org.example.tinder.server.request

import kotlinx.serialization.Serializable

@Serializable
data class SwipeRequest(
    val toUserId: String,
    val direction: String    // "LIKE", "DISLIKE", "SUPER_LIKE"
)
