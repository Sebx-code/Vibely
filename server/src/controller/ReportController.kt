package com.sebxcode.vibely.server.controller

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import com.sebxcode.vibely.server.request.ReportRequest
import com.sebxcode.vibely.server.request.validate
import com.sebxcode.vibely.server.security.authenticateFirebase
import com.sebxcode.vibely.server.service.ReportService

fun Route.reportRoutes(service: ReportService) {
    post("/api/reports") {
        val uid = authenticateFirebase()
        val request = call.receive<ReportRequest>().also { it.validate() }
        call.respond(HttpStatusCode.Created, service.report(uid, request))
    }
}
