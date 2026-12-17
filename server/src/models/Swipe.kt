package com.sebxcode.vibely.server.models

import com.google.cloud.Timestamp

enum class SwipeDirection { LIKE, DISLIKE, SUPER_LIKE }

data class Swipe(
    val id: String = "",
    val fromUserId: String = "",
    val toUserId: String = "",
    val direction: SwipeDirection = SwipeDirection.DISLIKE,
    val createdAt: Timestamp? = null
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "fromUserId" to fromUserId,
        "toUserId" to toUserId,
        "direction" to direction.name,
        "createdAt" to (createdAt ?: Timestamp.now())
    )

    companion object {
        fun fromMap(map: Map<String, Any?>, id: String): Swipe = Swipe(
            id = id,
            fromUserId = map["fromUserId"] as? String ?: "",
            toUserId = map["toUserId"] as? String ?: "",
            direction = try {
                SwipeDirection.valueOf(map["direction"] as? String ?: "DISLIKE")
            } catch (_: Exception) { SwipeDirection.DISLIKE },
            createdAt = map["createdAt"] as? Timestamp
        )
    }
}
