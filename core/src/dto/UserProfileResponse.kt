package com.sebxcode.vibely.server.dto

import kotlinx.serialization.Serializable

@Serializable
data class UserProfileResponse(
    val uid: String,
    val displayName: String,
    val birthDate: String,
    val gender: String?,
    val bio: String?,
    val latitude: Double?,
    val longitude: Double?,
    val interestedIn: List<String>,
    val minAge: Int,
    val maxAge: Int,
    val maxDistanceKm: Int,
    val isActive: Boolean,
    val isVerified: Boolean,
    val photos: List<PhotoResponse> = emptyList(),
    val interests: List<String> = emptyList()
)
