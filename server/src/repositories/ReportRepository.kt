package com.sebxcode.vibely.server.repositories

import com.sebxcode.vibely.server.config.FirebaseService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.models.Report

class ReportRepository {

    private val db get() = FirebaseService.firestore
    private val reportsCol get() = db.collection("reports")

    suspend fun createReport(report: Report): Report = withContext(Dispatchers.IO) {
        val docRef = reportsCol.document()
        db.runTransaction {tx ->
            listOf(report.reporterId, report.reportedId).forEach {uid ->
                val user=tx.get(db.collection("users").document(uid)).get()
                check(user.exists() && user.getBoolean("deleting")!=true) {"Account unavailable"}
            }
            tx.set(docRef,report.toMap())
        }.get()
        report.copy(id = docRef.id)
    }

    suspend fun getReportsByStatus(status: String, limit: Int = 50): List<Report> =
        withContext(Dispatchers.IO) {
            reportsCol
                .whereEqualTo("status", status)
                .orderBy("createdAt")
                .limit(limit)
                .get().get()
                .documents.map { Report.fromMap(it.data!!, it.id) }
        }

    suspend fun updateStatus(reportId: String, status: String) = withContext(Dispatchers.IO) {
        reportsCol.document(reportId).update("status", status).get()
    }
}
