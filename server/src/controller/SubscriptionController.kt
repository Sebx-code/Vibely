package com.sebxcode.vibely.server.controller

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import com.sebxcode.vibely.server.security.authenticateFirebase
import com.sebxcode.vibely.server.service.SubscriptionService

fun Route.subscriptionRoutes(service: SubscriptionService) {
    get("/api/subscriptions/me") {
        val uid = authenticateFirebase()
        call.respond(service.own(uid))
    }
}
