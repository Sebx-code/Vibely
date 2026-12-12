package org.example.tinder.server.service

import org.example.tinder.server.dto.ApiSuccess
import org.example.tinder.server.exception.ConflictException
import org.example.tinder.server.exception.ResourceNotFoundException
import org.example.tinder.server.models.Block
import org.example.tinder.server.models.MatchStatus
import org.example.tinder.server.models.User
import org.example.tinder.server.repository.BlockRepository
import org.example.tinder.server.request.BlockRequest

class BlockService(
    private val blockRepo: BlockRepository
) {
    suspend fun block(uid: String, request: BlockRequest): ApiSuccess {
        require(uid != request.blockedId) { "Cannot block yourself" }
        blockRepo.recordBlock(Block(blockerId = uid, blockedId = request.blockedId), MatchStatus.BLOCKED.name) { available, blocked ->
            if (!available) throw ResourceNotFoundException("Profil indisponible.")
            if (blocked) throw ConflictException("Un blocage existe déjà.")
        }
        return ApiSuccess("User blocked")
    }

    suspend fun unblock(uid: String, blockedId: String): ApiSuccess {
        blockRepo.removeBlock(uid, blockedId)
        return ApiSuccess("User unblocked")
    }

    suspend fun list(uid: String): List<String> {
        val blocked = blockRepo.getBlockedUsers(uid)
        return blocked
    }
}
