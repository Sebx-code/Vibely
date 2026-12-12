package org.example.tinder.server.controller

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.example.tinder.server.security.authenticateFirebase
import org.example.tinder.server.service.SubscriptionService

fun Route.subscriptionRoutes(service: SubscriptionService) {
    get("/api/subscriptions/me") {
        val uid = authenticateFirebase()
        call.respond(service.own(uid))
    }
}
