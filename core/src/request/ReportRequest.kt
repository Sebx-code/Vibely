package com.sebxcode.vibely.server.request

import kotlinx.serialization.Serializable

@Serializable
data class ReportRequest(
    val reportedId: String,
    val reason: String,
    val details: String? = null
)
