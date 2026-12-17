package com.sebxcode.vibely.server.dto

import kotlinx.serialization.Serializable

@Serializable data class HelpSource(val id: String, val title: String, val excerpt: String)
