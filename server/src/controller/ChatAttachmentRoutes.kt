package com.sebxcode.vibely.server.controller

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.utils.io.*
import java.util.UUID
import kotlinx.io.readByteArray
import com.sebxcode.vibely.server.service.CampusService
import com.sebxcode.vibely.server.service.ChatAttachmentKind

internal fun Route.chatAttachmentRoutes(service: CampusService, authenticate: suspend ApplicationCall.() -> UUID) {
    post("/conversations/{id}/messages/attachments/{kind}") {
        val actor = call.authenticate()
        val chat = UUID.fromString(requireNotNull(call.parameters["id"]))
        val key = requireNotNull(call.request.headers["X-Client-Message-Id"])
        val kind = requireNotNull(ChatAttachmentKind.entries.find { it.path == call.parameters["kind"] })
        val mime = call.request.contentType().withoutParameters().toString()
        if (!kind.accepts(mime)) {
            call.respond(HttpStatusCode.UnsupportedMediaType)
            return@post
        }
        if ((call.request.contentLength() ?: 0) > kind.inputLimit) {
            call.respond(HttpStatusCode.PayloadTooLarge)
            return@post
        }
        val input = call.receiveChannel().readBuffer(kind.inputLimit.toLong() + 1).readByteArray()
        if (input.size > kind.inputLimit) {
            call.respond(HttpStatusCode.PayloadTooLarge)
            return@post
        }
        call.respond(HttpStatusCode.Created, service.sendAttachment(actor, chat, key, kind, input))
    }
    get("/conversations/{id}/messages/{mid}/attachment") {
        val actor = call.authenticate()
        val chat = UUID.fromString(requireNotNull(call.parameters["id"]))
        val message = UUID.fromString(requireNotNull(call.parameters["mid"]))
        val (kind, bytes) = service.chatAttachment(actor, chat, message)
        call.response.header("X-Content-Type-Options", "nosniff")
        call.respondBytes(bytes, ContentType.parse(ChatAttachmentKind.valueOf(kind).mime))
    }
}
