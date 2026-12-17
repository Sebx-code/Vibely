package com.sebxcode.vibely.server.repositories

import com.sebxcode.vibely.server.config.FirebaseService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.models.Subscription

class SubscriptionRepository {

    private val db get() = FirebaseService.firestore
    private val subscriptionsCol get() = db.collection("subscriptions")

    suspend fun getSubscription(userId: String): Subscription? = withContext(Dispatchers.IO) {
        val doc = subscriptionsCol.document(userId).get().get()
        if (!doc.exists()) null
        else Subscription.fromMap(doc.data!!, doc.id)
    }

    suspend fun createOrUpdate(subscription: Subscription): Subscription =
        withContext(Dispatchers.IO) {
            subscriptionsCol.document(subscription.userId).set(subscription.toMap()).get()
            subscription
        }
}
