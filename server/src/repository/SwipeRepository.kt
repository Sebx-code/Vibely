package com.sebxcode.vibely.server.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.config.FirebaseService

class SwipeRepository {

    private val db get() = FirebaseService.firestore
    private val swipesCol get() = db.collection("swipes")

    suspend fun getSwipedUsers(uid: String): Set<String> = withContext(Dispatchers.IO) {
        swipesCol.whereEqualTo("fromUserId", uid).get().get().documents.mapNotNull { it.getString("toUserId") }.toSet()
    }

}
