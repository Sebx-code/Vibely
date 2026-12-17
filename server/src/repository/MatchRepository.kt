package com.sebxcode.vibely.server.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.config.FirebaseService
import com.sebxcode.vibely.server.models.Match
import com.sebxcode.vibely.server.models.MatchStatus

class MatchRepository {

    private val db get() = FirebaseService.firestore
    private val matchesCol get() = db.collection("matches")

    suspend fun getMatch(matchId: String): Match? = withContext(Dispatchers.IO) {
        val doc = matchesCol.document(matchId).get().get()
        if (!doc.exists()) null
        else Match.fromMap(doc.data!!, doc.id)
    }

    suspend fun getMatchesForUser(userId: String): List<Match> = withContext(Dispatchers.IO) {
        val asUser1 = matchesCol
            .whereEqualTo("user1Id", userId)
            .whereEqualTo("status", MatchStatus.ACTIVE.name)
            .get().get()
            .documents.map { Match.fromMap(it.data!!, it.id) }

        val asUser2 = matchesCol
            .whereEqualTo("user2Id", userId)
            .whereEqualTo("status", MatchStatus.ACTIVE.name)
            .get().get()
            .documents.map { Match.fromMap(it.data!!, it.id) }

        asUser1 + asUser2
    }

    suspend fun updateStatus(matchId: String, status: MatchStatus) = withContext(Dispatchers.IO) {
        matchesCol.document(matchId).update("status", status.name).get()
    }
}
