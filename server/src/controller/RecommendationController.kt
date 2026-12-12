package org.example.tinder.server.controller

import org.example.tinder.server.request.HelpRequest
import org.example.tinder.server.request.RecommendationRequest


import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.example.tinder.server.request.validate
import org.example.tinder.server.security.authenticateFirebase
import org.example.tinder.server.service.HelpService
import org.example.tinder.server.service.RecommendationService

fun Route.helpRoutes(help: HelpService, recommendations: RecommendationService) {
    post("/api/help") {
        authenticateFirebase()
        val request = call.receive<HelpRequest>().also { it.validate() }
        call.respond(help.answer(request.question))
    }
    post("/api/recommendations") {
        val uid = authenticateFirebase()
        val request = call.receive<RecommendationRequest>().also { it.validate() }
        call.respond(recommendations.search(uid, request))
    }
}
