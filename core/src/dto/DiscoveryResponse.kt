package org.example.tinder.server.dto

import kotlinx.serialization.Serializable

@Serializable
data class DiscoveryResponse(
    val profiles: List<DiscoveryProfile>,
    val nextCursor: String? = null,
    val locationRequired: Boolean = false
)
