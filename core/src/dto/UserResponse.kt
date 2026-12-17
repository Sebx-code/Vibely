package com.sebxcode.vibely.server.dto

import kotlinx.serialization.Serializable

@Serializable
data class UserResponse(
    val uid: String,
    val displayName: String,
    val age: Int,
    val gender: String?,
    val bio: String?,
    val photos: List<PhotoResponse> = emptyList(),
    val interests: List<String> = emptyList(),
    val isVerified: Boolean = false
)
