package com.sebxcode.vibely.server.repositories

import com.sebxcode.vibely.server.config.FirebaseService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.models.Match
import com.sebxcode.vibely.server.models.MatchStatus

class MatchRepository {

    private val db get() = FirebaseService.firestore
    private val matchesCol get() = db.collection("matches")

    suspend fun createMatch(match: Match): Match = withContext(Dispatchers.IO) {
        val docRef = matchesCol.add(match.toMap()).get()
        match.copy(id = docRef.id)
    }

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

    suspend fun existsBetween(user1Id: String, user2Id: String): Boolean =
        withContext(Dispatchers.IO) {
            val (u1, u2) = if (user1Id < user2Id) user1Id to user2Id else user2Id to user1Id
            matchesCol
                .whereEqualTo("user1Id", u1)
                .whereEqualTo("user2Id", u2)
                .limit(1)
                .get().get()
                .documents.isNotEmpty()
        }

    suspend fun updateStatus(matchId: String, status: MatchStatus) = withContext(Dispatchers.IO) {
        matchesCol.document(matchId).update("status", status.name).get()
    }
}
