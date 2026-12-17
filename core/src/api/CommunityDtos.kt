package com.sebxcode.vibely.api

import kotlinx.serialization.Serializable

@Serializable
enum class VerificationStatus { UNVERIFIED, PENDING, APPROVED, REJECTED, EXPIRED, SUSPENDED, OUT_OF_RANGE }

// Compatibility with the archived Firebase implementation.
typealias StudentStatus = VerificationStatus

@Serializable
data class VerificationState(val status: VerificationStatus, val reason: String? = null, val restriction: String? = null)

@Serializable
data class ReviewItem(val uid: String, val submissionId: String, val submittedAt: Long, val displayName: String)

@Serializable
data class ReviewDecision(val submissionId: String, val approve: Boolean, val reason: String = "", val verifiedBirthDate: String? = null)

@Serializable
data class CommunityPost(val id: String, val author: String, val text: String, val publishedAt: Long,
    val imagePath: String? = null, val reactions: Int = 0, val reacted: Boolean = false,
    val imageAlt: String? = null, val sensitive: Boolean = false, val saved: Boolean = false,
    val extraPhotos: List<PostPhoto> = emptyList(), val videoPath: String? = null,
    val target: CommentTarget? = null)

@Serializable
data class CommentTarget(val id: String, val author: String, val quote: String? = null)

@Serializable
data class NewComment(val text: String, val replyTo: String? = null, val mentionOf: String? = null)

@Serializable
data class NewPost(val text: String, val sensitive: Boolean = false)

@Serializable
data class CircleDto(val id: String, val name: String, val description: String, val role: String)

@Serializable
data class CircleMember(val uid: String, val role: String, val displayName: String? = null)

@Serializable
data class CircleRoleChange(val role: String)

@Serializable
data class NewCircle(val name: String, val description: String = "")

@Serializable
data class ResolveReport(val remove: Boolean? = null, val decision: String? = null)

@Serializable
data class ModerationReport(val id: String, val subject: String, val reason: String, val createdAt: String,
    val kind: String, val displayName: String, val context: String, val canSanction: Boolean)

@Serializable
data class AccountSanction(val id: String, val subject: String, val displayName: String,
    val imposedAt: String, val expiresAt: String?)
