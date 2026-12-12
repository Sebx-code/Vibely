package org.example.tinder.server.controller

import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.example.tinder.server.request.validateDiscovery
import org.example.tinder.server.security.authenticateFirebase
import org.example.tinder.server.service.DiscoveryService

fun Route.discoveryRoutes(service: DiscoveryService) {
    get("/api/discovery") {
        val uid = authenticateFirebase()
        val cursor = call.request.queryParameters["cursor"]
        val interest = call.request.queryParameters["interest"]
        validateDiscovery(cursor, interest)
        call.respond(service.discover(uid, cursor, interest))
    }
}
