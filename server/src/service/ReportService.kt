package com.sebxcode.vibely.server.service

import com.sebxcode.vibely.server.dto.ApiSuccess
import com.sebxcode.vibely.server.models.Report
import com.sebxcode.vibely.server.repository.ReportRepository
import com.sebxcode.vibely.server.request.ReportRequest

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
