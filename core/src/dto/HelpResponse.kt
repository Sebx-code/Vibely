package com.sebxcode.vibely.server.dto

import kotlinx.serialization.Serializable

@Serializable data class HelpResponse(val answer: String, val generated: Boolean, val sources: List<HelpSource>)
