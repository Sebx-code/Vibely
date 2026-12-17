package com.sebxcode.vibely.api

import kotlinx.serialization.Serializable

@Serializable
data class CreateUserRequest(
    val displayName: String,
    val birthDate: String,       // "YYYY-MM-DD"
    val gender: String? = null,
    val bio: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val interestedIn: List<String> = emptyList(),
    val minAge: Int = 18,
    val maxAge: Int = 99,
    val maxDistanceKm: Int = 50
)

@Serializable
data class UpdateUserRequest(
    val displayName: String? = null,
    val gender: String? = null,
    val bio: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val interestedIn: List<String>? = null,
    val minAge: Int? = null,
    val maxAge: Int? = null,
    val maxDistanceKm: Int? = null,
    val clearLocation: Boolean = false,
    val isActive: Boolean? = null
)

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

@Serializable
data class PhotoResponse(
    val id: String,
    val storagePath: String,
    val displayOrder: Int,
    val isPrimary: Boolean
)

@Serializable
data class AddPhotoRequest(
    val storagePath: String,
    val displayOrder: Int = 0,
    val isPrimary: Boolean = false
)
