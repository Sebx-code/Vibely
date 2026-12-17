package com.sebxcode.vibely.server.controller

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import com.sebxcode.vibely.server.request.BlockRequest
import com.sebxcode.vibely.server.request.validate
import com.sebxcode.vibely.server.security.authenticateFirebase
import com.sebxcode.vibely.server.service.BlockService

fun Route.blockRoutes(service: BlockService) {
    post("/api/blocks") {
        val uid = authenticateFirebase()
        val request = call.receive<BlockRequest>().also { it.validate() }
        call.respond(HttpStatusCode.Created, service.block(uid, request))
    }

    delete("/api/blocks/{blockedId}") {
        val uid = authenticateFirebase()
        val blockedId = pathId("blockedId")
        call.respond(service.unblock(uid, blockedId))
    }

    get("/api/blocks") {
        val uid = authenticateFirebase()
        call.respond(service.list(uid))
    }
}
