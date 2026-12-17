package com.sebxcode.vibely.api
import kotlinx.serialization.Serializable
@Serializable data class HelpRequest(val question: String)
@Serializable data class HelpSource(val id: String, val title: String, val excerpt: String)
@Serializable data class HelpResponse(val answer: String, val generated: Boolean, val sources: List<HelpSource>)

@Serializable data class RecommendationRequest(val question: String, val cursor: String? = null)
@Serializable data class RecommendationResponse(val profiles: List<DiscoveryProfile>, val explanation: HelpResponse, val nextCursor: String? = null, val locationRequired: Boolean = false)
