package org.example.tinder.server.request

import kotlinx.serialization.Serializable

@Serializable data class RecommendationRequest(val question: String, val cursor: String? = null)
