package com.sebxcode.vibely.server.request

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
