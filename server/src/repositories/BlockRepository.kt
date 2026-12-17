package com.sebxcode.vibely.server.repositories

import com.sebxcode.vibely.server.config.FirebaseService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.models.Block

class BlockRepository {

    private val db get() = FirebaseService.firestore
    private val blocksCol get() = db.collection("blocks")

    suspend fun createBlock(block: Block): Block = withContext(Dispatchers.IO) {
        val docRef = blocksCol.document()
        db.runTransaction {tx ->
            listOf(block.blockerId, block.blockedId).forEach {uid ->
                val user=tx.get(db.collection("users").document(uid)).get()
                check(user.exists() && user.getBoolean("deleting")!=true) {"Account unavailable"}
            }
            tx.set(docRef,block.toMap())
        }.get()
        block.copy(id = docRef.id)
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
