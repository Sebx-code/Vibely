package com.sebxcode.vibely.server.controller

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import com.sebxcode.vibely.server.security.authenticateFirebase
import com.sebxcode.vibely.server.service.MatchService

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
