package com.sebxcode.vibely.server.models

import com.google.cloud.Timestamp

enum class MessageType { TEXT, IMAGE }

data class Message(
    val id: String = "",
    val conversationId: String = "",
    val senderId: String = "",
    val messageType: MessageType = MessageType.TEXT,
    val content: String = "",
    val sentAt: Timestamp? = null,
    val readAt: Timestamp? = null
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "conversationId" to conversationId,
        "senderId" to senderId,
        "messageType" to messageType.name,
        "content" to content,
        "sentAt" to (sentAt ?: Timestamp.now()),
        "readAt" to readAt
    )

    companion object {
        fun fromMap(map: Map<String, Any?>, id: String): Message = Message(
            id = id,
            conversationId = map["conversationId"] as? String ?: "",
            senderId = map["senderId"] as? String ?: "",
            messageType = try {
                MessageType.valueOf(map["messageType"] as? String ?: "TEXT")
            } catch (_: Exception) { MessageType.TEXT },
            content = map["content"] as? String ?: "",
            sentAt = map["sentAt"] as? Timestamp,
            readAt = map["readAt"] as? Timestamp
        )
    }
}
