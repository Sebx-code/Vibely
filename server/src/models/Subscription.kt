package com.sebxcode.vibely.server.models

import com.google.cloud.Timestamp

enum class SubscriptionPlan { FREE, PLUS, GOLD }
enum class SubscriptionStatus { ACTIVE, EXPIRED, CANCELED, PENDING }

data class Subscription(
    val userId: String = "",
    val plan: SubscriptionPlan = SubscriptionPlan.FREE,
    val status: SubscriptionStatus = SubscriptionStatus.ACTIVE,
    val expiresAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "userId" to userId,
        "plan" to plan.name,
        "status" to status.name,
        "expiresAt" to expiresAt,
        "updatedAt" to (updatedAt ?: Timestamp.now())
    )

    companion object {
        fun fromMap(map: Map<String, Any?>, userId: String): Subscription = Subscription(
            userId = userId,
            plan = try {
                SubscriptionPlan.valueOf(map["plan"] as? String ?: "FREE")
            } catch (_: Exception) { SubscriptionPlan.FREE },
            status = try {
                SubscriptionStatus.valueOf(map["status"] as? String ?: "ACTIVE")
            } catch (_: Exception) { SubscriptionStatus.ACTIVE },
            expiresAt = map["expiresAt"] as? Timestamp,
            updatedAt = map["updatedAt"] as? Timestamp
        )
    }
}
