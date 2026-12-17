package com.sebxcode.vibely.server.controller

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.utils.io.*
import kotlinx.io.readByteArray
import com.sebxcode.vibely.api.*
import com.sebxcode.vibely.server.plugins.authenticateFirebase
import com.sebxcode.vibely.server.plugins.authenticateStudent
import com.sebxcode.vibely.server.service.StudentCommunityService

fun Route.studentCommunityRoutes(service: StudentCommunityService = StudentCommunityService()) {
    suspend fun RoutingContext.reviewer(): String? {
        val uid = authenticateFirebase() ?: return null
        service.requireReviewer(uid)
        call.response.header(HttpHeaders.CacheControl, "private, no-store")
        return uid
    }

    get("/api/student-verification") {
        val uid = authenticateFirebase() ?: return@get
        call.response.header(HttpHeaders.CacheControl, "private, no-store")
        call.respond(service.status(uid))
    }
    post("/api/student-verification") {
        val uid = authenticateFirebase() ?: return@post
        val bytes = call.receiveChannel().readBuffer(5L * 1024 * 1024 + 1).readByteArray()
        call.respond(HttpStatusCode.Created, service.submit(uid, bytes))
    }
    get("/api/admin/verifications") {
        reviewer() ?: return@get
        call.respond(service.pending())
    }
    get("/api/admin/verifications/{uid}/proof/{version}") {
        reviewer() ?: return@get
        val bytes = service.proof(pathId("uid"), pathId("version"))
        call.respondBytes(bytes, ContentType.Image.JPEG)
    }
    post("/api/admin/verifications/{uid}/decision") {
        val reviewer = reviewer() ?: return@post
        val uid = pathId("uid")
        val decision = call.receive<ReviewDecision>()
        require(decision.submissionId.length in 1..64 && decision.reason.length <= 240)
        require(decision.approve || decision.reason.isNotBlank()) { "Indiquez le motif du refus." }
        call.respond(service.decide(uid, reviewer, decision))
    }
    get("/api/feed") {
        val uid = authenticateStudent() ?: return@get
        call.response.header(HttpHeaders.CacheControl, "private, no-store")
        call.respond(service.feed(uid))
    }
    post("/api/feed") {
        val uid = authenticateStudent() ?: return@post
        val text = call.receive<NewPost>().text.trim()
        require(text.length in 1..500) { "Écrivez entre 1 et 500 caractères." }
        call.respond(HttpStatusCode.Created, service.publish(uid, text))
    }
}
