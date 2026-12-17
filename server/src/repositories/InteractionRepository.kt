package com.sebxcode.vibely.server.repositories

import com.google.cloud.Timestamp
import com.sebxcode.vibely.server.config.FirebaseService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.api.SwipeResponse
import com.sebxcode.vibely.server.models.*
import java.security.MessageDigest

internal fun recordId(vararg values: String): String = MessageDigest.getInstance("SHA-256")
    .digest(values.joinToString("\u0000").toByteArray()).joinToString("") { "%02x".format(it) }

/** A shared pair document serializes simultaneous reciprocal swipes and retries. */
class InteractionRepository {
    suspend fun swipe(uid: String, target: String, direction: SwipeDirection): SwipeResponse = withContext(Dispatchers.IO) {
        val db = FirebaseService.firestore
        val ordered = listOf(uid, target).sorted()
        val pairId = recordId(*ordered.toTypedArray())
        val lock = db.collection("interaction_pairs").document(pairId)
        db.runTransaction { tx ->
            tx.get(lock).get()
            val me = tx.get(db.collection("users").document(uid)).get()
            val other = tx.get(db.collection("users").document(target)).get()
            check(me.exists() && other.exists()) { "Profile not found" }
            check(me.getBoolean("isActive") != false && other.getBoolean("isActive") != false) { "Profile is inactive" }
            val blocks = db.collection("blocks")
            val blocked = tx.get(blocks.whereEqualTo("blockerId", uid).whereEqualTo("blockedId", target)).get().documents.isNotEmpty() ||
                tx.get(blocks.whereEqualTo("blockerId", target).whereEqualTo("blockedId", uid)).get().documents.isNotEmpty()
            check(!blocked) { "Cannot interact with this user" }
            val swipes = db.collection("swipes")
            val existing = tx.get(swipes.whereEqualTo("fromUserId", uid).whereEqualTo("toUserId", target)).get().documents.firstOrNull()
            if (existing != null) check(existing.getString("direction") == direction.name) { "A different swipe already exists" }
            val reciprocal = tx.get(swipes.whereEqualTo("fromUserId", target).whereEqualTo("toUserId", uid)).get().documents.any {
                it.getString("direction") in listOf("LIKE", "SUPER_LIKE")
            }
            val previousMatch = tx.get(db.collection("matches").whereEqualTo("user1Id", ordered[0]).whereEqualTo("user2Id", ordered[1])).get().documents.firstOrNull()
            val positive = direction != SwipeDirection.DISLIKE
            val matched = positive && reciprocal && (previousMatch == null || previousMatch.getString("status") == "ACTIVE")
            val matchId = if (matched) previousMatch?.id ?: pairId else null
            val swipeId = existing?.id ?: recordId(uid, target)
            if (existing == null) tx.set(swipes.document(swipeId), Swipe(fromUserId=uid,toUserId=target,direction=direction).toMap())
            if (matched && previousMatch == null) {
                tx.set(db.collection("matches").document(pairId), Match.createOrdered(uid,target).toMap())
                tx.set(db.collection("conversations").document(pairId), Conversation(matchId=pairId).toMap())
            }
            tx.set(lock, mapOf("updatedAt" to Timestamp.now(),"user1Id" to ordered[0],"user2Id" to ordered[1]))
            SwipeResponse(swipeId, matched, matchId)
        }.get()
    }
}
