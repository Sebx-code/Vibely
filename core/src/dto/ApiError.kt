package com.sebxcode.vibely.server.dto

import kotlinx.serialization.Serializable

@Serializable
data class ApiError(
    val error: String,
    val message: String
)
