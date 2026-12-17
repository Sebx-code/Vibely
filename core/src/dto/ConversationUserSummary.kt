package com.sebxcode.vibely.server.dto

import kotlinx.serialization.Serializable

@Serializable
data class ConversationUserSummary(
    val uid: String,
    val displayName: String,
    val primaryPhotoPath: String? = null
)
