package org.example.tinder.server.controller

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.utils.io.*
import kotlinx.io.readByteArray
import org.example.tinder.server.request.AddPhotoRequest
import org.example.tinder.server.request.MAX_PHOTO_BYTES
import org.example.tinder.server.request.photoOrder
import org.example.tinder.server.request.primaryFlag
import org.example.tinder.server.request.validate
import org.example.tinder.server.request.validatePhotoBytes
import org.example.tinder.server.security.authenticateFirebase
import org.example.tinder.server.service.PhotoService

fun Route.photoRoutes(service: PhotoService) {
    post("/api/users/me/photos") {
        val uid = authenticateFirebase()
        val request = call.receive<AddPhotoRequest>().also { it.validate() }
        call.respond(HttpStatusCode.Created, service.addPhoto(uid, request))
    }

    post("/api/users/me/photos/upload") {
        val uid = authenticateFirebase()
        val bytes = call.receiveChannel().readBuffer(MAX_PHOTO_BYTES.toLong() + 1).readByteArray().also(::validatePhotoBytes)
        val displayOrder = photoOrder(call.request.queryParameters["displayOrder"])
        val isPrimary = primaryFlag(call.request.queryParameters["isPrimary"])
        call.respond(HttpStatusCode.Created, service.upload(uid, bytes, displayOrder, isPrimary))
    }

    put("/api/users/me/photos/{photoId}/primary") {
        val uid = authenticateFirebase()
        val photoId = pathId("photoId")
        call.respond(service.setPrimary(uid, photoId))
    }

    get("/api/users/me/photos") {
        val uid = authenticateFirebase()
        call.respond(service.photos(uid))
    }

    delete("/api/users/me/photos/{photoId}") {
        val uid = authenticateFirebase()
        val photoId = pathId("photoId")
        call.respond(service.deletePhoto(uid, photoId))
    }

    get("/api/photos/{photoId}") {
        val uid = authenticateFirebase()
        val photoId = pathId("photoId")
        val photo = service.readPhoto(uid, photoId)
        call.response.header(HttpHeaders.CacheControl, "private, no-store")
        call.respondBytes(photo.bytes, photo.contentType)
    }
}
