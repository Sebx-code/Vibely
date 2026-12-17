package com.sebxcode.vibely.server.request

import kotlinx.serialization.Serializable

@Serializable data class HelpRequest(val question: String)
