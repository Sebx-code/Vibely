package com.sebxcode.vibely.server.repository

import com.google.cloud.Timestamp
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.config.FirebaseService
import com.sebxcode.vibely.server.models.Conversation
import com.sebxcode.vibely.server.models.Match
import com.sebxcode.vibely.server.models.Swipe
import com.sebxcode.vibely.server.models.SwipeDirection

internal fun recordId(vararg values: String): String = MessageDigest.getInstance("SHA-256")
    .digest(values.joinToString("\u0000").toByteArray()).joinToString("") { "%02x".format(it) }

/** A shared pair document serializes simultaneous reciprocal swipes and retries. */
class InteractionRepository : SwipeTransaction {
    override suspend fun record(uid: String, target: String, direction: SwipeDirection, shouldMatch: (SwipeState) -> Boolean): RecordedSwipe = withContext(Dispatchers.IO) {
        val db = FirebaseService.firestore
        val ordered = listOf(uid, target).sorted()
        val pairId = recordId(*ordered.toTypedArray())
        val lock = db.collection("interaction_pairs").document(pairId)
        db.runTransaction { tx ->
            tx.get(lock).get()
            val me = tx.get(db.collection("users").document(uid)).get()
            val other = tx.get(db.collection("users").document(target)).get()
            val blocks = db.collection("blocks")
            val blocked = tx.get(blocks.whereEqualTo("blockerId", uid).whereEqualTo("blockedId", target)).get().documents.isNotEmpty() ||
                tx.get(blocks.whereEqualTo("blockerId", target).whereEqualTo("blockedId", uid)).get().documents.isNotEmpty()
            val swipes = db.collection("swipes")
            val existing = tx.get(swipes.whereEqualTo("fromUserId", uid).whereEqualTo("toUserId", target)).get().documents.firstOrNull()
            val reciprocal = tx.get(swipes.whereEqualTo("fromUserId", target).whereEqualTo("toUserId", uid)).get().documents.firstOrNull()?.getString("direction")
            val previousMatch = tx.get(db.collection("matches").whereEqualTo("user1Id", ordered[0]).whereEqualTo("user2Id", ordered[1])).get().documents.firstOrNull()
            val matched = shouldMatch(SwipeState(
                me.exists() && other.exists(),
                me.getBoolean("isActive") != false && other.getBoolean("isActive") != false,
                blocked, existing?.getString("direction"), reciprocal, previousMatch?.getString("status")
            ))
            val matchId = if (matched) previousMatch?.id ?: pairId else null
            val swipeId = existing?.id ?: recordId(uid, target)
            if (existing == null) tx.set(swipes.document(swipeId), Swipe(fromUserId=uid,toUserId=target,direction=direction).toMap())
            if (matched && previousMatch == null) {
                tx.set(db.collection("matches").document(pairId), Match.createOrdered(uid,target).toMap())
                tx.set(db.collection("conversations").document(pairId), Conversation(matchId=pairId).toMap())
            }
            tx.set(lock, mapOf("updatedAt" to Timestamp.now(),"user1Id" to ordered[0],"user2Id" to ordered[1]))
            RecordedSwipe(swipeId, matchId)
        }.get()
    }
}
