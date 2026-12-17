package com.sebxcode.vibely.server.service

import com.sebxcode.vibely.server.dto.ApiSuccess
import com.sebxcode.vibely.server.exception.ConflictException
import com.sebxcode.vibely.server.exception.ResourceNotFoundException
import com.sebxcode.vibely.server.models.Block
import com.sebxcode.vibely.server.models.MatchStatus
import com.sebxcode.vibely.server.models.User
import com.sebxcode.vibely.server.repository.BlockRepository
import com.sebxcode.vibely.server.request.BlockRequest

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
