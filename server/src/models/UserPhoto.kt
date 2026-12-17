package com.sebxcode.vibely.server.models

import com.google.cloud.Timestamp

data class UserPhoto(
    val id: String = "",
    val userId: String = "",
    val storagePath: String = "",
    val displayOrder: Int = 0,
    val isPrimary: Boolean = false,
    val createdAt: Timestamp? = null
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "userId" to userId,
        "storagePath" to storagePath,
        "displayOrder" to displayOrder,
        "isPrimary" to isPrimary,
        "createdAt" to (createdAt ?: Timestamp.now())
    )

    companion object {
        fun fromMap(map: Map<String, Any?>, id: String): UserPhoto = UserPhoto(
            id = id,
            userId = map["userId"] as? String ?: "",
            storagePath = map["storagePath"] as? String ?: "",
            displayOrder = (map["displayOrder"] as? Long)?.toInt() ?: 0,
            isPrimary = map["isPrimary"] as? Boolean ?: false,
            createdAt = map["createdAt"] as? Timestamp
        )
    }
}
