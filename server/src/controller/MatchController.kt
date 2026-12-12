package org.example.tinder.server.controller

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.example.tinder.server.security.authenticateFirebase
import org.example.tinder.server.service.MatchService

fun Route.matchRoutes(service: MatchService) {
    get("/api/matches") {
        val uid = authenticateFirebase()
        call.respond(service.list(uid))
    }

    put("/api/matches/{matchId}/unmatch") {
        val uid = authenticateFirebase()
        val matchId = pathId("matchId")
        call.respond(service.unmatch(uid, matchId))
    }
}
