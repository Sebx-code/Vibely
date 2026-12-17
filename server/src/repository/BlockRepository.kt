package com.sebxcode.vibely.server.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.config.FirebaseService
import com.sebxcode.vibely.server.models.Block

class BlockRepository {

    private val db get() = FirebaseService.firestore
    private val blocksCol get() = db.collection("blocks")

    suspend fun recordBlock(block: Block, revokedStatus: String, authorize: (Boolean, Boolean) -> Unit): Unit = withContext(Dispatchers.IO) {
        val members = listOf(block.blockerId, block.blockedId).sorted()
        val pair = db.collection("interaction_pairs").document(recordId(*members.toTypedArray()))
        db.runTransaction { tx ->
            tx.get(pair).get()
            val available = members.all { uid ->
                val user = tx.get(db.collection("users").document(uid)).get()
                user.exists() && user.getBoolean("deleting") != true
            }
            fun exists(from: String, to: String) = tx.get(blocksCol.whereEqualTo("blockerId", from)
                .whereEqualTo("blockedId", to).limit(1)).get().documents.isNotEmpty()
            authorize(available, exists(members[0], members[1]) || exists(members[1], members[0]))
            val matches = tx.get(db.collection("matches").whereEqualTo("user1Id", members[0])
                .whereEqualTo("user2Id", members[1])).get().documents
            tx.set(blocksCol.document(), block.toMap())
            matches.forEach { tx.update(it.reference, "status", revokedStatus) }
            tx.set(pair, mapOf("user1Id" to members[0], "user2Id" to members[1]))
        }.get()
    }

    suspend fun isBlocked(userId1: String, userId2: String): Boolean =
        withContext(Dispatchers.IO) {
            val forward = blocksCol
                .whereEqualTo("blockerId", userId1)
                .whereEqualTo("blockedId", userId2)
                .limit(1).get().get().documents.isNotEmpty()
            if (forward) return@withContext true
            blocksCol
                .whereEqualTo("blockerId", userId2)
                .whereEqualTo("blockedId", userId1)
                .limit(1).get().get().documents.isNotEmpty()
        }

    suspend fun getExcludedUsers(uid: String): Set<String> = withContext(Dispatchers.IO) {
        val forward = blocksCol.whereEqualTo("blockerId", uid).get().get().documents.mapNotNull { it.getString("blockedId") }
        val reverse = blocksCol.whereEqualTo("blockedId", uid).get().get().documents.mapNotNull { it.getString("blockerId") }
        (forward + reverse).toSet()
    }

    suspend fun removeBlock(blockerId: String, blockedId: String) = withContext(Dispatchers.IO) {
        blocksCol
            .whereEqualTo("blockerId", blockerId)
            .whereEqualTo("blockedId", blockedId)
            .get().get()
            .documents.forEach { blocksCol.document(it.id).delete().get() }
    }

    suspend fun getBlockedUsers(blockerId: String): List<String> = withContext(Dispatchers.IO) {
        blocksCol.whereEqualTo("blockerId", blockerId)
            .get().get()
            .documents.mapNotNull { it.getString("blockedId") }
    }
}
