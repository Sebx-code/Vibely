package com.sebxcode.vibely.server.service

import com.sebxcode.vibely.server.dto.SwipeResponse
import com.sebxcode.vibely.server.exception.ConflictException
import com.sebxcode.vibely.server.exception.ForbiddenException
import com.sebxcode.vibely.server.exception.ResourceNotFoundException
import com.sebxcode.vibely.server.exception.ValidationException
import com.sebxcode.vibely.server.models.SwipeDirection
import com.sebxcode.vibely.server.repository.SwipeTransaction
import com.sebxcode.vibely.server.request.SwipeRequest

class SwipeService(private val transaction: SwipeTransaction) {
    suspend fun swipe(uid: String, request: SwipeRequest): SwipeResponse {
        if (uid == request.toUserId) throw ValidationException("Vous ne pouvez pas liker votre profil.")
        val direction = SwipeDirection.valueOf(request.direction)
        val result = transaction.record(uid, request.toUserId, direction) { state ->
            if (!state.accountsExist) throw ResourceNotFoundException("Profil introuvable.")
            if (!state.accountsVisible || state.blocked) throw ForbiddenException("Profil indisponible.")
            if (state.previousDirection != null && state.previousDirection != direction.name)
                throw ConflictException("Ce profil a déjà reçu un autre choix.")
            direction != SwipeDirection.DISLIKE && state.reciprocalDirection in setOf("LIKE", "SUPER_LIKE") &&
                (state.matchStatus == null || state.matchStatus == "ACTIVE")
        }
        return SwipeResponse(result.id, result.matchId != null, result.matchId)
    }
}
