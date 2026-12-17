package com.sebxcode.vibely.server.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.config.FirebaseService

class SystemRepository {
    suspend fun checkConnection() = withContext(Dispatchers.IO) {
        FirebaseService.firestore.collection("users").limit(1).select("isActive").get().get()
        Unit
    }

    suspend fun hasDeletion(uid: String): Boolean = withContext(Dispatchers.IO) {
        FirebaseService.firestore.collection("account_deletions").document(uid).get().get().exists()
    }
}
