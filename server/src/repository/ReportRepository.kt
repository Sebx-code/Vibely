package org.example.tinder.server.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.example.tinder.server.config.FirebaseService
import org.example.tinder.server.models.Report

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

}
