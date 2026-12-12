package org.example.tinder.server.controller

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.example.tinder.server.request.ReportRequest
import org.example.tinder.server.request.validate
import org.example.tinder.server.security.authenticateFirebase
import org.example.tinder.server.service.ReportService

fun Route.reportRoutes(service: ReportService) {
    post("/api/reports") {
        val uid = authenticateFirebase()
        val request = call.receive<ReportRequest>().also { it.validate() }
        call.respond(HttpStatusCode.Created, service.report(uid, request))
    }
}
