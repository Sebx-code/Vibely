package com.sebxcode.vibely.server.routes

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import com.sebxcode.vibely.api.*
import com.sebxcode.vibely.server.models.Report
import com.sebxcode.vibely.server.plugins.authenticateFirebase
import com.sebxcode.vibely.server.repositories.ReportRepository

fun Route.reportRoutes() {
    val reportRepo = ReportRepository()

    route("/api/reports") {

        // POST /api/reports - Report a user
        post {
            val uid = authenticateFirebase() ?: return@post
            val request = call.receive<ReportRequest>()

            require(request.reason.isNotBlank() && request.reason.length <= 100 && (request.details?.length ?: 0) <= 1000) { "Invalid report" }
            require(request.reportedId.isNotBlank() && request.reportedId.length <= 128 && '/' !in request.reportedId) { "Invalid user" }
            require(uid != request.reportedId) { "Cannot report yourself" }

            reportRepo.createReport(
                Report(
                    reporterId = uid,
                    reportedId = request.reportedId,
                    reason = request.reason,
                    details = request.details
                )
            )
            call.respond(HttpStatusCode.Created, ApiSuccess("Report submitted"))
        }
    }
}
