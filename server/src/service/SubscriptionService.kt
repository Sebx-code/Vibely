package org.example.tinder.server.service

import org.example.tinder.server.dto.SubscriptionResponse
import org.example.tinder.server.repository.SubscriptionRepository
import org.example.tinder.server.utils.TimestampUtil

class SubscriptionService(
    private val subscriptionRepo: SubscriptionRepository
) {
    suspend fun own(uid: String): SubscriptionResponse {
        val sub = subscriptionRepo.getSubscription(uid)

        return if (sub == null) SubscriptionResponse(uid, "FREE", "ACTIVE", null)
        else SubscriptionResponse(sub.userId, sub.plan.name, sub.status.name, TimestampUtil.toIsoString(sub.expiresAt))
    }
}
