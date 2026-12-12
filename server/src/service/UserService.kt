package org.example.tinder.server.service

import org.example.tinder.server.dto.ApiSuccess
import org.example.tinder.server.dto.UserProfileResponse
import org.example.tinder.server.dto.UserResponse
import org.example.tinder.server.exception.ResourceNotFoundException
import org.example.tinder.server.exception.ValidationException
import org.example.tinder.server.mapper.toPrivate
import org.example.tinder.server.mapper.toPublic
import org.example.tinder.server.models.User
import org.example.tinder.server.repository.BlockRepository
import org.example.tinder.server.repository.UserRepository
import org.example.tinder.server.request.CreateUserRequest
import org.example.tinder.server.request.UpdateUserRequest
import org.example.tinder.server.utils.AgeUtil
import org.example.tinder.server.utils.canViewProfile

class UserService(
    private val userRepo: UserRepository,
    private val blockRepo: BlockRepository,
    private val deletions: AccountDeletionService
) {
    suspend fun create(uid: String, request: CreateUserRequest): ApiSuccess {
        if (!AgeUtil.isAtLeast18(request.birthDate)) throw ValidationException("Il faut avoir au moins 18 ans.")
        val user = User(
            uid = uid,
            displayName = request.displayName,
            birthDate = request.birthDate,
            gender = request.gender,
            bio = request.bio,
            latitude = request.latitude,
            longitude = request.longitude,
            interestedIn = request.interestedIn,
            minAge = request.minAge,
            maxAge = request.maxAge,
            maxDistanceKm = request.maxDistanceKm
        )
        userRepo.createUser(user)

        return ApiSuccess("Profile created for $uid")
    }

    suspend fun own(uid: String): UserProfileResponse {
        val user = userRepo.getUser(uid)
            ?: throw ResourceNotFoundException("Profile not found")

        val photos = userRepo.getUserPhotos(uid)
        val interests = userRepo.getInterests(uid)

        return user.toPrivate(photos, interests)
    }

    suspend fun update(uid: String, request: UpdateUserRequest): ApiSuccess {
        val updates = mutableMapOf<String, Any?>()
        request.displayName?.let { updates["displayName"] = it }
        request.gender?.let { updates["gender"] = it }
        request.bio?.let { updates["bio"] = it }
        request.latitude?.let { updates["latitude"] = it }
        request.longitude?.let { updates["longitude"] = it }
        if (request.clearLocation) {
            updates["latitude"] = null
            updates["longitude"] = null
        }
        request.interestedIn?.let { updates["interestedIn"] = it }
        request.minAge?.let { updates["minAge"] = it }
        request.maxAge?.let { updates["maxAge"] = it }
        request.maxDistanceKm?.let { updates["maxDistanceKm"] = it }
        request.isActive?.let { updates["isActive"] = it }

        userRepo.updateUser(uid, updates) { current ->
            if ((request.maxAge ?: current.maxAge) < (request.minAge ?: current.minAge))
                throw ValidationException("Tranche d’âge invalide.")
        }
        return ApiSuccess("Profile updated")
    }

    suspend fun publicProfile(uid: String, targetUid: String): UserResponse {
        val user = userRepo.getUser(targetUid)
            ?: throw ResourceNotFoundException("User not found")

        if(!canViewProfile(uid,targetUid,user.isActive,blockRepo.isBlocked(uid,targetUid)))
            throw ResourceNotFoundException("Profile unavailable")
        val photos = userRepo.getUserPhotos(targetUid)
        val interests = userRepo.getInterests(targetUid)
        return user.toPublic(photos, interests)
    }

    suspend fun deleteAccount(uid: String): ApiSuccess {
        deletions.delete(uid)
        return ApiSuccess("Account deleted")
    }

    suspend fun setInterests(uid: String, interests: List<String>): ApiSuccess {
        userRepo.setInterests(uid, interests.distinct())
        return ApiSuccess("Interests updated")
    }

}
