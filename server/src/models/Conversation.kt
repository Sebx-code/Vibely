package com.sebxcode.vibely.server.models

import com.google.cloud.Timestamp

data class Conversation(
    val id: String = "",
    val matchId: String = "",
    val lastMessage: String? = null,
    val lastMessageAt: Timestamp? = null,
    val createdAt: Timestamp? = null
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "matchId" to matchId,
        "lastMessage" to lastMessage,
        "lastMessageAt" to lastMessageAt,
        "createdAt" to (createdAt ?: Timestamp.now())
    )

    companion object {
        fun fromMap(map: Map<String, Any?>, id: String): Conversation = Conversation(
            id = id,
            matchId = map["matchId"] as? String ?: "",
            lastMessage = map["lastMessage"] as? String,
            lastMessageAt = map["lastMessageAt"] as? Timestamp,
            createdAt = map["createdAt"] as? Timestamp
        )
    }
}
