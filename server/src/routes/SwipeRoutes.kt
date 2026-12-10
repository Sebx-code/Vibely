package org.example.tinder.server.routes

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.example.tinder.api.SwipeRequest
import org.example.tinder.server.models.SwipeDirection
import org.example.tinder.server.plugins.authenticateFirebase
import org.example.tinder.server.repositories.InteractionRepository

fun Route.swipeRoutes() {
    val repository = InteractionRepository()
    post("/api/swipes") {
        val uid = authenticateFirebase() ?: return@post
        val request = call.receive<SwipeRequest>()
        require(request.toUserId.isNotBlank() && request.toUserId.length <= 128 && '/' !in request.toUserId && uid != request.toUserId) { "Invalid target" }
        val direction = runCatching { SwipeDirection.valueOf(request.direction) }.getOrElse { throw IllegalArgumentException("Invalid swipe direction") }
        call.respond(HttpStatusCode.Created, repository.swipe(uid, request.toUserId, direction))
    }
}
