package com.sebxcode.vibely.server.service

import com.sebxcode.vibely.server.dto.SubscriptionResponse
import com.sebxcode.vibely.server.repository.SubscriptionRepository
import com.sebxcode.vibely.server.utils.TimestampUtil

class SubscriptionService(
    private val subscriptionRepo: SubscriptionRepository
) {
    suspend fun own(uid: String): SubscriptionResponse {
        val sub = subscriptionRepo.getSubscription(uid)

        return if (sub == null) SubscriptionResponse(uid, "FREE", "ACTIVE", null)
        else SubscriptionResponse(sub.userId, sub.plan.name, sub.status.name, TimestampUtil.toIsoString(sub.expiresAt))
    }
}
