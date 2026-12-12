package org.example.tinder.server.service

import org.example.tinder.server.dto.SwipeResponse
import org.example.tinder.server.exception.ConflictException
import org.example.tinder.server.exception.ForbiddenException
import org.example.tinder.server.exception.ResourceNotFoundException
import org.example.tinder.server.exception.ValidationException
import org.example.tinder.server.models.SwipeDirection
import org.example.tinder.server.repository.SwipeTransaction
import org.example.tinder.server.request.SwipeRequest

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
