package com.sebxcode.vibely.server.routes

import io.ktor.server.response.*
import io.ktor.server.routing.*
import com.sebxcode.vibely.api.*
import com.sebxcode.vibely.server.plugins.authenticateFirebase
import com.sebxcode.vibely.server.repositories.SubscriptionRepository
import com.sebxcode.vibely.server.utils.TimestampUtil

fun Route.subscriptionRoutes() {
    val subscriptionRepo = SubscriptionRepository()

    route("/api/subscriptions") {

        // GET /api/subscriptions/me - Get my subscription
        get("/me") {
            val uid = authenticateFirebase() ?: return@get
            val sub = subscriptionRepo.getSubscription(uid)

            if (sub == null) {
                call.respond(SubscriptionResponse(
                    userId = uid,
                    plan = "FREE",
                    status = "ACTIVE",
                    expiresAt = null
                ))
            } else {
                // Rule #7: validate server-side
                call.respond(SubscriptionResponse(
                    userId = sub.userId,
                    plan = sub.plan.name,
                    status = sub.status.name,
                    expiresAt = TimestampUtil.toIsoString(sub.expiresAt)
                ))
            }
        }
    }
}
