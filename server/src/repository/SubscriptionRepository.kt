package com.sebxcode.vibely.server.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.config.FirebaseService
import com.sebxcode.vibely.server.models.Subscription

class SubscriptionRepository {

    private val db get() = FirebaseService.firestore
    private val subscriptionsCol get() = db.collection("subscriptions")

    suspend fun getSubscription(userId: String): Subscription? = withContext(Dispatchers.IO) {
        val doc = subscriptionsCol.document(userId).get().get()
        if (!doc.exists()) null
        else Subscription.fromMap(doc.data!!, doc.id)
    }

}
