package com.sebxcode.vibely.server.controller

import com.sebxcode.vibely.server.request.HelpRequest
import com.sebxcode.vibely.server.request.RecommendationRequest


import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import com.sebxcode.vibely.server.request.validate
import com.sebxcode.vibely.server.security.authenticateFirebase
import com.sebxcode.vibely.server.service.HelpService
import com.sebxcode.vibely.server.service.RecommendationService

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
