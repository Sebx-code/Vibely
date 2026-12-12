package org.example.tinder.server.dto

import kotlinx.serialization.Serializable

@Serializable
data class ApiSuccess(
    val message: String
)
