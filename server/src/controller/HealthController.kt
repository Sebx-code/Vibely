package com.sebxcode.vibely.server.controller

import io.ktor.server.response.*
import io.ktor.server.routing.*
import com.sebxcode.vibely.server.service.HealthService

fun Route.healthRoutes(service: HealthService) {
    get("/") { call.respondText("Vibely API is running") }
    get("/health") { call.respondText("Server is healthy") }
    get("/health/firebase") {
        service.check()
        call.respondText("Firebase Firestore connected successfully")
    }
}
