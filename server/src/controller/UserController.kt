package com.sebxcode.vibely.server.controller

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.utils.io.*
import kotlinx.io.readByteArray
import com.sebxcode.vibely.server.request.CreateUserRequest
import com.sebxcode.vibely.server.request.UpdateUserRequest
import com.sebxcode.vibely.server.request.validate
import com.sebxcode.vibely.server.request.validateInterests
import com.sebxcode.vibely.server.security.authenticateFirebase
import com.sebxcode.vibely.server.service.UserService

fun Route.userRoutes(service: UserService) {
    post("/api/users") {
        val uid = authenticateFirebase()
        val request = call.receive<CreateUserRequest>().also { it.validate() }
        call.respond(HttpStatusCode.Created, service.create(uid, request))
    }

    get("/api/users/me") {
        val uid = authenticateFirebase()
        call.respond(service.own(uid))
    }

    put("/api/users/me") {
        val uid = authenticateFirebase()
        val request = call.receive<UpdateUserRequest>().also { it.validate() }
        call.respond(service.update(uid, request))
    }

    get("/api/users/{uid}") {
        val uid = authenticateFirebase()
        val targetUid = pathId("uid")
        call.respond(service.publicProfile(uid, targetUid))
    }

    delete("/api/users/me") {
        val uid = authenticateFirebase(deletion = true)
        call.respond(service.deleteAccount(uid))
    }

    put("/api/users/me/interests") {
        val uid = authenticateFirebase()
        val interests = call.receive<List<String>>().also(::validateInterests)
        call.respond(service.setInterests(uid, interests))
    }

}
