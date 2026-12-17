package com.sebxcode.vibely.api

import kotlinx.serialization.Serializable

@Serializable
data class ActivityNotice(
    val id: String,
    val kind: String,
    val targetId: String,
    val actorName: String,
    val createdAt: Long,
    val read: Boolean = false
)

@Serializable
data class ReadNotices(val ids: List<String>)
