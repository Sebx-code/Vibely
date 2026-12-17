package com.sebxcode.vibely.server.request

import kotlinx.serialization.Serializable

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
