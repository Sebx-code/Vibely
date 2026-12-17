package com.sebxcode.vibely.server.repository

import com.google.cloud.firestore.Blob
import com.google.cloud.firestore.DocumentSnapshot
import com.google.cloud.firestore.Query
import com.google.cloud.firestore.Transaction
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.api.*
import com.sebxcode.vibely.server.config.FirebaseService

class StudentCommunityRepository {
    private val db get() = FirebaseService.firestore
    private fun status(uid: String) = db.collection("student_verifications").document(uid)
    private fun proof(uid: String) = db.collection("student_proofs").document(uid)
    private fun state(doc: DocumentSnapshot) = VerificationState(
        doc.getString("status")?.let(StudentStatus::valueOf) ?: StudentStatus.UNVERIFIED, doc.getString("reason")
    )

    suspend fun get(uid: String) = withContext(Dispatchers.IO) { state(status(uid).get().get()) }

    private fun activeProfile(tx: Transaction, uid: String): String {
        val user = tx.get(db.collection("users").document(uid)).get()
        check(user.exists() && user.getBoolean("deleting") != true) { "Profil indisponible." }
        return user.getString("displayName") ?: error("Profil incomplet.")
    }

    suspend fun submit(uid: String, jpeg: ByteArray) = withContext(Dispatchers.IO) {
        val version = UUID.randomUUID().toString()
        db.runTransaction { tx ->
            val name = activeProfile(tx, uid)
            val previous = state(tx.get(status(uid)).get()).status
            check(previous == StudentStatus.UNVERIFIED || previous == StudentStatus.REJECTED) { "Demande déjà traitée ou en attente." }
            tx.set(status(uid), mapOf("status" to "PENDING", "displayName" to name,
                "submissionId" to version, "submittedAt" to System.currentTimeMillis()))
            tx.set(proof(uid), mapOf("submissionId" to version, "image" to Blob.fromBytes(jpeg)))
            VerificationState(StudentStatus.PENDING)
        }.get()
    }

    suspend fun pending() = withContext(Dispatchers.IO) {
        db.collection("student_verifications").whereEqualTo("status", "PENDING").limit(50).get().get().documents.map {
            ReviewItem(it.id, requireNotNull(it.getString("submissionId")), requireNotNull(it.getLong("submittedAt")),
                requireNotNull(it.getString("displayName")))
        }.sortedBy(ReviewItem::submittedAt)
    }

    suspend fun image(uid: String, version: String) = withContext(Dispatchers.IO) {
        val doc = proof(uid).get().get()
        if (doc.getString("submissionId") != version) throw NoSuchElementException("Justificatif indisponible.")
        doc.getBlob("image")?.toBytes() ?: throw NoSuchElementException("Justificatif indisponible.")
    }

    suspend fun decide(uid: String, reviewer: String, decision: ReviewDecision) = withContext(Dispatchers.IO) {
        db.runTransaction { tx ->
            val doc = tx.get(status(uid)).get()
            check(state(doc).status == StudentStatus.PENDING && doc.getString("submissionId") == decision.submissionId) {
                "Cette demande a déjà été traitée ou remplacée."
            }
            val result = if (decision.approve) StudentStatus.APPROVED else StudentStatus.REJECTED
            val reason = decision.reason.trim().takeUnless { decision.approve }
            tx.update(status(uid), mapOf("status" to result.name, "reason" to reason, "reviewer" to reviewer,
                "reviewedAt" to System.currentTimeMillis()))
            tx.delete(proof(uid))
            VerificationState(result, reason)
        }.get()
    }

    suspend fun feed(excluded: Set<String>) = withContext(Dispatchers.IO) {
        db.collection("community_posts").orderBy("publishedAt", Query.Direction.DESCENDING).limit(50).get().get().documents
            .filter { it.getString("authorId") !in excluded }.map {
                CommunityPost(it.id, requireNotNull(it.getString("author")), requireNotNull(it.getString("text")),
                    requireNotNull(it.getLong("publishedAt")))
            }
    }

    suspend fun publish(uid: String, text: String) = withContext(Dispatchers.IO) {
        val ref = db.collection("community_posts").document()
        db.runTransaction { tx ->
            val name = activeProfile(tx, uid)
            if (state(tx.get(status(uid)).get()).status != StudentStatus.APPROVED) throw SecurityException("Vérification requise.")
            val now = System.currentTimeMillis()
            tx.set(ref, mapOf("authorId" to uid, "author" to name, "text" to text, "publishedAt" to now))
            CommunityPost(ref.id, name, text, now)
        }.get()
    }
}
