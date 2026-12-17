package com.sebxcode.vibely.server.service

import com.sebxcode.vibely.server.dto.ApiSuccess
import com.sebxcode.vibely.server.dto.ConversationUserSummary
import com.sebxcode.vibely.server.dto.MatchResponse
import com.sebxcode.vibely.server.exception.ForbiddenException
import com.sebxcode.vibely.server.exception.ResourceNotFoundException
import com.sebxcode.vibely.server.models.Match
import com.sebxcode.vibely.server.models.MatchStatus
import com.sebxcode.vibely.server.repository.BlockRepository
import com.sebxcode.vibely.server.repository.MatchRepository
import com.sebxcode.vibely.server.repository.UserRepository
import com.sebxcode.vibely.server.utils.TimestampUtil

class MatchService(
    private val matchRepo: MatchRepository,
    private val userRepo: UserRepository,
    private val blockRepo: BlockRepository
) {
    suspend fun list(uid: String): List<MatchResponse> {
        val matches = matchRepo.getMatchesForUser(uid)

        val response = matches.mapNotNull { match ->
            val otherUid = if (match.user1Id == uid) match.user2Id else match.user1Id
            if (blockRepo.isBlocked(uid, otherUid)) return@mapNotNull null
            val otherUser = userRepo.getUser(otherUid)
            val primaryPhoto = userRepo.getPrimaryPhoto(otherUid)

            MatchResponse(
                id = match.id,
                otherUser = ConversationUserSummary(
                    uid = otherUid,
                    displayName = otherUser?.displayName ?: "Unknown",
                    primaryPhotoPath = primaryPhoto?.storagePath
                ),
                status = match.status.name,
                createdAt = TimestampUtil.toIsoStringNonNull(match.createdAt)
            )
        }
        return response
    }

    suspend fun unmatch(uid: String, matchId: String): ApiSuccess {
        val match = matchRepo.getMatch(matchId)
            ?: throw ResourceNotFoundException("Match not found")

        if (uid !in listOf(match.user1Id, match.user2Id)) throw ForbiddenException("Match inaccessible.")

        matchRepo.updateStatus(matchId, MatchStatus.UNMATCHED)
        return ApiSuccess("Unmatched")
    }
}
