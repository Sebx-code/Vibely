package org.example.tinder.server.routes

import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.example.tinder.api.*
import org.example.tinder.server.models.MatchStatus
import org.example.tinder.server.plugins.authenticateFirebase
import org.example.tinder.server.repositories.MatchRepository
import org.example.tinder.server.repositories.UserRepository
import org.example.tinder.server.utils.TimestampUtil

fun Route.matchRoutes() {
    val matchRepo = MatchRepository()
    val userRepo = UserRepository()

    route("/api/matches") {

        // GET /api/matches - List my matches
        get {
            val uid = authenticateFirebase() ?: return@get
            val matches = matchRepo.getMatchesForUser(uid)

            val response = matches.map { match ->
                val otherUid = if (match.user1Id == uid) match.user2Id else match.user1Id
                val otherUser = userRepo.getUser(otherUid)
                val primaryPhoto = userRepo.getPrimaryPhoto(otherUid)

                MatchResponse(
                    id = match.id,
                    otherUser = ConversationUserSummary(
                        uid = otherUid,
                        displayName = otherUser?.displayName ?: "Unknown",
                        primaryPhotoPath = primaryPhoto?.storagePath
                    ),
                    status = match.status.name,
                    createdAt = TimestampUtil.toIsoStringNonNull(match.createdAt)
                )
            }
            call.respond(response)
        }

        // PUT /api/matches/{matchId}/unmatch
        put("/{matchId}/unmatch") {
            val uid = authenticateFirebase() ?: return@put
            val matchId = call.parameters["matchId"]
                ?: throw IllegalArgumentException("Missing matchId")
            val match = matchRepo.getMatch(matchId)
                ?: throw NoSuchElementException("Match not found")

            check(match.user1Id == uid || match.user2Id == uid) {
                throw SecurityException("Not your match")
            }

            matchRepo.updateStatus(matchId, MatchStatus.UNMATCHED)
            call.respond(ApiSuccess("Unmatched"))
        }
    }
}
