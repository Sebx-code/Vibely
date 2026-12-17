package com.sebxcode.vibely.server.routes

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import com.sebxcode.vibely.api.*
import com.sebxcode.vibely.server.models.Block
import com.sebxcode.vibely.server.models.MatchStatus
import com.sebxcode.vibely.server.plugins.authenticateFirebase
import com.sebxcode.vibely.server.repositories.BlockRepository
import com.sebxcode.vibely.server.repositories.MatchRepository

fun Route.blockRoutes() {
    val blockRepo = BlockRepository()
    val matchRepo = MatchRepository()

    route("/api/blocks") {

        // POST /api/blocks - Block a user
        post {
            val uid = authenticateFirebase() ?: return@post
            val request = call.receive<BlockRequest>()

            require(uid != request.blockedId) { "Cannot block yourself" }
            check(!blockRepo.isBlocked(uid, request.blockedId)) {
                "User already blocked"
            }

            blockRepo.createBlock(Block(blockerId = uid, blockedId = request.blockedId))

            // Auto-unmatch if matched
            val matches = matchRepo.getMatchesForUser(uid)
            matches.filter { match ->
                match.user1Id == request.blockedId || match.user2Id == request.blockedId
            }.forEach { match ->
                matchRepo.updateStatus(match.id, MatchStatus.BLOCKED)
            }

            call.respond(HttpStatusCode.Created, ApiSuccess("User blocked"))
        }

        // DELETE /api/blocks/{blockedId} - Unblock a user
        delete("/{blockedId}") {
            val uid = authenticateFirebase() ?: return@delete
            val blockedId = call.parameters["blockedId"]
                ?: throw IllegalArgumentException("Missing blockedId")
            blockRepo.removeBlock(uid, blockedId)
            call.respond(ApiSuccess("User unblocked"))
        }

        // GET /api/blocks - List blocked users
        get {
            val uid = authenticateFirebase() ?: return@get
            val blocked = blockRepo.getBlockedUsers(uid)
            call.respond(blocked)
        }
    }
}
