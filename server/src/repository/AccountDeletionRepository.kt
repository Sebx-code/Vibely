package com.sebxcode.vibely.server.repository

import com.google.cloud.firestore.Query
import com.google.cloud.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.config.FirebaseService
import com.sebxcode.vibely.server.utils.PhotoStorage

class AccountDeletionRepository {
    private val db get() = FirebaseService.firestore
    private fun job(uid: String) = db.collection("account_deletions").document(uid)
    suspend fun pending(): List<String> = withContext(Dispatchers.IO) {
        db.collection("account_deletions").whereEqualTo("complete",false).get().get().documents.map { it.id }
    }
    suspend fun begin(uid: String): Boolean = withContext(Dispatchers.IO) {
        db.runTransaction { tx ->
            if (tx.get(job(uid)).get().getBoolean("complete") == true) return@runTransaction false
            tx.set(job(uid), mapOf("complete" to false))
            tx.set(db.collection("users").document(uid), mapOf("deleting" to true, "isActive" to false), SetOptions.merge())
            true
        }.get()
    }
    suspend fun purge(uid: String): Unit = withContext(Dispatchers.IO) {
        fun remove(query: Query) {
            while(true) {
                val docs=query.limit(200).get().get().documents
                if(docs.isEmpty()) break
                val batch=db.batch();docs.forEach {batch.delete(it.reference)};batch.commit().get()
            }
        }
        // Keep parent records until their children are gone, so retries can rediscover them.
        for(field in listOf("user1Id","user2Id")) {
            val matches=db.collection("matches").whereEqualTo(field,uid).get().get().documents
            for(match in matches) {
                val conversations=db.collection("conversations").whereEqualTo("matchId",match.id).get().get().documents
                for(conversation in conversations) {
                    remove(db.collection("messages").whereEqualTo("conversationId",conversation.id))
                    conversation.reference.delete().get()
                }
                val pair=recordId(*listOfNotNull(match.getString("user1Id"),match.getString("user2Id")).sorted().toTypedArray())
                db.collection("interaction_pairs").document(pair).delete().get()
                match.reference.delete().get()
            }
        }
        val photos=db.collection("user_photos").whereEqualTo("userId",uid).get().get().documents
        for(photo in photos) {PhotoStorage.delete(photo.id);photo.reference.delete().get()}
        for((collection,fields) in mapOf(
            "user_interests" to listOf("userId"),"swipes" to listOf("fromUserId","toUserId"),
            "blocks" to listOf("blockerId","blockedId"),"reports" to listOf("reporterId","reportedId"),
            "messages" to listOf("senderId"),"interaction_pairs" to listOf("user1Id","user2Id"))) {
            if(collection=="swipes") for(field in fields) {
                db.collection(collection).whereEqualTo(field,uid).get().get().documents.forEach {swipe ->
                    val pair=listOfNotNull(swipe.getString("fromUserId"),swipe.getString("toUserId")).sorted()
                    if(pair.size==2) db.collection("interaction_pairs").document(recordId(*pair.toTypedArray())).delete().get()
                }
            }
            fields.forEach {remove(db.collection(collection).whereEqualTo(it,uid))}
        }
        db.collection("student_proofs").document(uid).delete().get()
        db.collection("student_verifications").document(uid).delete().get()
        remove(db.collection("community_posts").whereEqualTo("authorId",uid))
        db.collection("subscriptions").document(uid).delete().get()
        Unit
    }
    suspend fun finish(uid: String): Unit = withContext(Dispatchers.IO) {
        db.batch().apply {
            delete(db.collection("users").document(uid))
            set(job(uid), mapOf("complete" to true))
        }.commit().get()
    }
}
