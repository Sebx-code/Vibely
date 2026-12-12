package org.example.tinder.server.dto

import kotlinx.serialization.Serializable

@Serializable data class RecommendationResponse(val profiles: List<DiscoveryProfile>, val explanation: HelpResponse, val nextCursor: String? = null, val locationRequired: Boolean = false)
