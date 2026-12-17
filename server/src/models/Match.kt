package com.sebxcode.vibely.server.models

import com.google.cloud.Timestamp

enum class MatchStatus { ACTIVE, UNMATCHED, BLOCKED }

data class Match(
    val id: String = "",
    val user1Id: String = "",
    val user2Id: String = "",
    val status: MatchStatus = MatchStatus.ACTIVE,
    val createdAt: Timestamp? = null
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "user1Id" to user1Id,
        "user2Id" to user2Id,
        "status" to status.name,
        "createdAt" to (createdAt ?: Timestamp.now())
    )

    companion object {
        /** Ensures user1Id < user2Id for consistent ordering */
        fun createOrdered(userA: String, userB: String): Match {
            val (u1, u2) = if (userA < userB) userA to userB else userB to userA
            return Match(user1Id = u1, user2Id = u2)
        }

        fun fromMap(map: Map<String, Any?>, id: String): Match = Match(
            id = id,
            user1Id = map["user1Id"] as? String ?: "",
            user2Id = map["user2Id"] as? String ?: "",
            status = try {
                MatchStatus.valueOf(map["status"] as? String ?: "ACTIVE")
            } catch (_: Exception) { MatchStatus.ACTIVE },
            createdAt = map["createdAt"] as? Timestamp
        )
    }
}
