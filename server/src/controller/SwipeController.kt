package com.sebxcode.vibely.server.controller

import io.ktor.http.HttpStatusCode
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import com.sebxcode.vibely.server.request.SwipeRequest
import com.sebxcode.vibely.server.request.validate
import com.sebxcode.vibely.server.security.authenticateFirebase
import com.sebxcode.vibely.server.service.SwipeService

fun Route.swipeRoutes(service: SwipeService) {
    post("/api/swipes") {
        val uid = authenticateFirebase()
        val request = call.receive<SwipeRequest>().also { it.validate() }
        call.respond(HttpStatusCode.Created, service.swipe(uid, request))
    }
}
