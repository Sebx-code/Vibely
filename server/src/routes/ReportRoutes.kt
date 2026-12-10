package org.example.tinder.server.routes

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.example.tinder.api.*
import org.example.tinder.server.models.Report
import org.example.tinder.server.plugins.authenticateFirebase
import org.example.tinder.server.repositories.ReportRepository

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
