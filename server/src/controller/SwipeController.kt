package org.example.tinder.server.controller

import io.ktor.http.HttpStatusCode
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.example.tinder.server.request.SwipeRequest
import org.example.tinder.server.request.validate
import org.example.tinder.server.security.authenticateFirebase
import org.example.tinder.server.service.SwipeService

fun Route.swipeRoutes(service: SwipeService) {
    post("/api/swipes") {
        val uid = authenticateFirebase()
        val request = call.receive<SwipeRequest>().also { it.validate() }
        call.respond(HttpStatusCode.Created, service.swipe(uid, request))
    }
}
