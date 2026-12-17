package com.sebxcode.vibely.server.models

import com.google.cloud.Timestamp

enum class ReportStatus { PENDING, REVIEWED, CLOSED }

data class Report(
    val id: String = "",
    val reporterId: String = "",
    val reportedId: String = "",
    val reason: String = "",
    val details: String? = null,
    val status: ReportStatus = ReportStatus.PENDING,
    val createdAt: Timestamp? = null
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "reporterId" to reporterId,
        "reportedId" to reportedId,
        "reason" to reason,
        "details" to details,
        "status" to status.name,
        "createdAt" to (createdAt ?: Timestamp.now())
    )

    companion object {
        fun fromMap(map: Map<String, Any?>, id: String): Report = Report(
            id = id,
            reporterId = map["reporterId"] as? String ?: "",
            reportedId = map["reportedId"] as? String ?: "",
            reason = map["reason"] as? String ?: "",
            details = map["details"] as? String,
            status = try {
                ReportStatus.valueOf(map["status"] as? String ?: "PENDING")
            } catch (_: Exception) { ReportStatus.PENDING },
            createdAt = map["createdAt"] as? Timestamp
        )
    }
}
