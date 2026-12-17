package com.sebxcode.vibely.server.repositories

import com.sebxcode.vibely.server.config.FirebaseService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.models.Swipe
import com.sebxcode.vibely.server.models.SwipeDirection

class SwipeRepository {

    private val db get() = FirebaseService.firestore
    private val swipesCol get() = db.collection("swipes")

    suspend fun getSwipedUsers(uid: String): Set<String> = withContext(Dispatchers.IO) {
        swipesCol.whereEqualTo("fromUserId", uid).get().get().documents.mapNotNull { it.getString("toUserId") }.toSet()
    }

    suspend fun createSwipe(swipe: Swipe): Swipe = withContext(Dispatchers.IO) {
        val docRef = swipesCol.add(swipe.toMap()).get()
        swipe.copy(id = docRef.id)
    }

    suspend fun getExistingSwipe(fromUserId: String, toUserId: String): Swipe? =
        withContext(Dispatchers.IO) {
            swipesCol
                .whereEqualTo("fromUserId", fromUserId)
                .whereEqualTo("toUserId", toUserId)
                .limit(1)
                .get().get()
                .documents.firstOrNull()?.let { Swipe.fromMap(it.data!!, it.id) }
        }

    /** Check if the other user has already LIKED us (reciprocal) */
    suspend fun hasReciprocalLike(fromUserId: String, toUserId: String): Boolean =
        withContext(Dispatchers.IO) {
            swipesCol
                .whereEqualTo("fromUserId", toUserId)
                .whereEqualTo("toUserId", fromUserId)
                .get().get()
                .documents.any {
                    val dir = it.getString("direction")
                    dir == SwipeDirection.LIKE.name || dir == SwipeDirection.SUPER_LIKE.name
                }
        }
}
