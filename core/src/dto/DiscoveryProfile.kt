package org.example.tinder.server.dto

import kotlinx.serialization.Serializable

@Serializable
data class DiscoveryProfile(val user: UserResponse, val distanceKm: Int? = null)
