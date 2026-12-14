package org.example.tinder.api

import kotlinx.serialization.Serializable

@Serializable
enum class VerificationStatus { UNVERIFIED, PENDING, APPROVED, REJECTED, EXPIRED, SUSPENDED, OUT_OF_RANGE }

// Compatibility with the archived Firebase implementation.
typealias StudentStatus = VerificationStatus

@Serializable
data class VerificationState(val status: VerificationStatus, val reason: String? = null)

@Serializable
data class ReviewItem(val uid: String, val submissionId: String, val submittedAt: Long, val displayName: String)

@Serializable
data class ReviewDecision(val submissionId: String, val approve: Boolean, val reason: String = "", val verifiedBirthDate: String? = null)

@Serializable
data class CommunityPost(val id: String, val author: String, val text: String, val publishedAt: Long,
    val imagePath: String? = null, val reactions: Int = 0, val reacted: Boolean = false)

@Serializable
data class NewPost(val text: String)

@Serializable
data class CircleDto(val id: String, val name: String, val description: String, val role: String)

@Serializable
data class NewCircle(val name: String, val description: String = "")

@Serializable
data class ResolveReport(val remove: Boolean)
