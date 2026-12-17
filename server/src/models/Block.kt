package com.sebxcode.vibely.server.models

import com.google.cloud.Timestamp

data class Block(
    val id: String = "",
    val blockerId: String = "",
    val blockedId: String = "",
    val createdAt: Timestamp? = null
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "blockerId" to blockerId,
        "blockedId" to blockedId,
        "createdAt" to (createdAt ?: Timestamp.now())
    )

    companion object {
        fun fromMap(map: Map<String, Any?>, id: String): Block = Block(
            id = id,
            blockerId = map["blockerId"] as? String ?: "",
            blockedId = map["blockedId"] as? String ?: "",
            createdAt = map["createdAt"] as? Timestamp
        )
    }
}
