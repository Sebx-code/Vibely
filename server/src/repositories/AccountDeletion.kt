package com.sebxcode.vibely.server.repositories

import com.sebxcode.vibely.server.config.FirebaseService
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.AuthErrorCode
import com.google.cloud.firestore.Query
import com.google.cloud.firestore.SetOptions
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.utils.PhotoStorage

/** Restartable deletion: deny normal access first; delete Auth last. No background promise. */
class AccountDeletion {
    companion object { private val mutex=Mutex() }
    suspend fun resumePending() {
        val pending=withContext(Dispatchers.IO) {FirebaseService.firestore.collection("account_deletions").whereEqualTo("complete",false).get().get().documents.map {it.id}}
        pending.forEach {delete(it)}
    }
    suspend fun delete(uid: String) = mutex.withLock { withContext(Dispatchers.IO) {
        val db=FirebaseService.firestore
        val job=db.collection("account_deletions").document(uid)
        if(job.get().get().getBoolean("complete")==true) return@withContext
        job.set(mapOf("complete" to false)).get()
        db.collection("users").document(uid).set(mapOf("deleting" to true,"isActive" to false),SetOptions.merge()).get()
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
        try {FirebaseService.auth.deleteUser(uid)} catch(e: FirebaseAuthException) {
            if(e.authErrorCode!=AuthErrorCode.USER_NOT_FOUND) throw e
        }
        db.collection("users").document(uid).delete().get()
        // Minimal marker prevents stale-token access and makes a lost-response retry safe.
        job.set(mapOf("complete" to true)).get()
    } }
}
