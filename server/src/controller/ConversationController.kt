package com.sebxcode.vibely.server.controller

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import com.sebxcode.vibely.server.request.SendMessageRequest
import com.sebxcode.vibely.server.request.validate
import com.sebxcode.vibely.server.security.authenticateFirebase
import com.sebxcode.vibely.server.service.ConversationService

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
