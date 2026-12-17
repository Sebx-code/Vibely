package com.sebxcode.vibely.server.controller

import io.ktor.server.response.*
import io.ktor.server.routing.*
import com.sebxcode.vibely.server.request.validateDiscovery
import com.sebxcode.vibely.server.security.authenticateFirebase
import com.sebxcode.vibely.server.service.DiscoveryService

fun Route.discoveryRoutes(service: DiscoveryService) {
    get("/api/discovery") {
        val uid = authenticateFirebase()
        val cursor = call.request.queryParameters["cursor"]
        val interest = call.request.queryParameters["interest"]
        validateDiscovery(cursor, interest)
        call.respond(service.discover(uid, cursor, interest))
    }
}
