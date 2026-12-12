package org.example.tinder.server.controller

import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.example.tinder.server.service.HealthService

fun Route.healthRoutes(service: HealthService) {
    get("/") { call.respondText("Tinder API is running") }
    get("/health") { call.respondText("Server is healthy") }
    get("/health/firebase") {
        service.check()
        call.respondText("Firebase Firestore connected successfully")
    }
}
