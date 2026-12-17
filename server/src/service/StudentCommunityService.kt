package com.sebxcode.vibely.server.service

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.api.ReviewDecision
import com.sebxcode.vibely.api.StudentStatus
import com.sebxcode.vibely.server.repository.StudentCommunityRepository
import com.sebxcode.vibely.server.repositories.BlockRepository

class StudentCommunityService(
    private val store: StudentCommunityRepository = StudentCommunityRepository(),
    private val blocks: BlockRepository = BlockRepository(),
    private val reviewers: Set<String> = System.getenv("STUDENT_REVIEWER_UIDS").orEmpty()
        .split(',').map(String::trim).filter(String::isNotEmpty).toSet()
) {
    suspend fun status(uid: String) = store.get(uid)
    suspend fun approved(uid: String) = status(uid).status == StudentStatus.APPROVED

    suspend fun submit(uid: String, bytes: ByteArray) =
        store.submit(uid, withContext(Dispatchers.Default) { studentProofJpeg(bytes) })

    fun requireReviewer(uid: String) {
        if (uid !in reviewers) throw SecurityException("Accès réservé à la vérification étudiante.")
    }

    suspend fun pending() = store.pending()
    suspend fun proof(uid: String, version: String) = store.image(uid, version)

    suspend fun decide(uid: String, reviewer: String, decision: ReviewDecision) =
        if (uid == reviewer) throw SecurityException("Un autre administrateur doit examiner cette demande.")
        else store.decide(uid, reviewer, decision)

    suspend fun feed(uid: String) = store.feed(blocks.getExcludedUsers(uid))
    suspend fun publish(uid: String, text: String) = store.publish(uid, text)
}
