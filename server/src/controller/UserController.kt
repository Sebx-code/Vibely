package org.example.tinder.server.controller

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.utils.io.*
import kotlinx.io.readByteArray
import org.example.tinder.server.request.CreateUserRequest
import org.example.tinder.server.request.UpdateUserRequest
import org.example.tinder.server.request.validate
import org.example.tinder.server.request.validateInterests
import org.example.tinder.server.security.authenticateFirebase
import org.example.tinder.server.service.UserService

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
