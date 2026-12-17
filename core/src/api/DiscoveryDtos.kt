package com.sebxcode.vibely.api

import kotlinx.serialization.Serializable

@Serializable
data class DiscoveryProfile(val user: UserResponse, val distanceKm: Int? = null)
@Serializable
data class DiscoveryResponse(
    val profiles: List<DiscoveryProfile>,
    val nextCursor: String? = null,
    val locationRequired: Boolean = false
)
