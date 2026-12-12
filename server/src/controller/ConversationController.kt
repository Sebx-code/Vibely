package org.example.tinder.server.controller

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.example.tinder.server.request.SendMessageRequest
import org.example.tinder.server.request.validate
import org.example.tinder.server.security.authenticateFirebase
import org.example.tinder.server.service.ConversationService

fun Route.conversationRoutes(service: ConversationService) {
    get("/api/conversations") {
        val uid = authenticateFirebase()
        call.respond(service.list(uid))
    }

    get("/api/conversations/{id}/messages") {
        val uid = authenticateFirebase()
        val conversationId = pathId("id")
        call.respond(service.messages(uid, conversationId))
    }

    post("/api/conversations/{id}/messages") {
        val uid = authenticateFirebase()
        val conversationId = pathId("id")
        val request = call.receive<SendMessageRequest>().also { it.validate() }
        call.respond(HttpStatusCode.Created, service.send(uid, conversationId, request))
    }

    put("/api/conversations/{id}/messages/{messageId}/read") {
        val uid = authenticateFirebase()
        val conversationId = pathId("id")
        val messageId = pathId("messageId")
        call.respond(service.markRead(uid, conversationId, messageId))
    }
}
