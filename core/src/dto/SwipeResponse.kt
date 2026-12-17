package com.sebxcode.vibely.server.dto

import kotlinx.serialization.Serializable

@Serializable
data class SwipeResponse(
    val swipeId: String,
    val matched: Boolean,
    val matchId: String? = null
)
