package org.example.tinder.server.service

import org.example.tinder.server.dto.ApiSuccess
import org.example.tinder.server.dto.ConversationUserSummary
import org.example.tinder.server.dto.MatchResponse
import org.example.tinder.server.exception.ForbiddenException
import org.example.tinder.server.exception.ResourceNotFoundException
import org.example.tinder.server.models.Match
import org.example.tinder.server.models.MatchStatus
import org.example.tinder.server.repository.BlockRepository
import org.example.tinder.server.repository.MatchRepository
import org.example.tinder.server.repository.UserRepository
import org.example.tinder.server.utils.TimestampUtil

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
