package org.example.tinder.server.service

import org.example.tinder.server.dto.ApiSuccess
import org.example.tinder.server.models.Report
import org.example.tinder.server.repository.ReportRepository
import org.example.tinder.server.request.ReportRequest

class ReportService(
    private val reportRepo: ReportRepository
) {
    suspend fun report(uid: String, request: ReportRequest): ApiSuccess {
        require(uid != request.reportedId) { "Cannot report yourself" }

        reportRepo.createReport(
            Report(
                reporterId = uid,
                reportedId = request.reportedId,
                reason = request.reason,
                details = request.details
            )
        )
        return ApiSuccess("Report submitted")
    }
}
