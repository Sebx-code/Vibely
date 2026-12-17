package com.sebxcode.vibely.server.service

import kotlin.math.ceil
import com.sebxcode.vibely.server.dto.DiscoveryProfile
import com.sebxcode.vibely.server.dto.DiscoveryResponse
import com.sebxcode.vibely.server.exception.ResourceNotFoundException
import com.sebxcode.vibely.server.mapper.toPublic
import com.sebxcode.vibely.server.models.User
import com.sebxcode.vibely.server.repository.BlockRepository
import com.sebxcode.vibely.server.repository.MatchRepository
import com.sebxcode.vibely.server.repository.SwipeRepository
import com.sebxcode.vibely.server.repository.UserRepository
import com.sebxcode.vibely.server.utils.AgeUtil
import com.sebxcode.vibely.server.utils.GeoUtil

class DiscoveryService(
    private val users: UserRepository,
    private val blocks: BlockRepository,
    private val swipes: SwipeRepository,
    private val matches: MatchRepository
) {
    suspend fun discover(uid: String, cursor: String? = null, category: String? = null): DiscoveryResponse {
        val me = users.getUser(uid) ?: throw ResourceNotFoundException("Create your profile first")
        if (!me.isActive || !isAdult(me)) return DiscoveryResponse(emptyList())

        val excluded = blocks.getExcludedUsers(uid) + swipes.getSwipedUsers(uid) +
            matches.getMatchesForUser(uid).flatMap { listOf(it.user1Id, it.user2Id) } + uid
        val ranked = mutableListOf<Pair<Int, DiscoveryProfile>>()
        var after = cursor
        do {
            val documents = users.pageAfter(after)
            for (candidate in documents) {
                if (candidate.uid in excluded || !eligibleForDiscovery(me, candidate)) continue
                val interests = users.getInterests(candidate.uid)
                if (category != null && category !in interests) continue
                val distance = discoveryDistance(me, candidate)
                val photos = users.getUserPhotos(candidate.uid)
                val profile = DiscoveryProfile(candidate.toPublic(photos, interests), distance?.let { ceil(it).toInt() })
                ranked += preferenceScore(me, candidate, distance) to profile
            }
            after = if (documents.size == 30) documents.last().uid else null
        } while (ranked.isEmpty() && after != null)

        val ordered = ranked.sortedWith(compareByDescending<Pair<Int, DiscoveryProfile>> { it.first }
            .thenBy { it.second.distanceKm ?: Int.MAX_VALUE })
        return DiscoveryResponse(ordered.map { it.second }, after)
    }
}

private fun isAdult(user: User): Boolean = runCatching { AgeUtil.isAtLeast18(user.birthDate) }.getOrDefault(false)

fun eligibleForDiscovery(me: User, candidate: User): Boolean =
    me.uid != candidate.uid && me.isActive && candidate.isActive && isAdult(me) && isAdult(candidate)

internal fun discoveryDistance(me: User, candidate: User): Double? {
    if (me.latitude == null || me.longitude == null || candidate.latitude == null || candidate.longitude == null) return null
    return GeoUtil.distanceKm(me.latitude, me.longitude, candidate.latitude, candidate.longitude)
}

internal fun preferenceScore(me: User, candidate: User, distance: Double?): Int {
    val criteria = listOf(
        me.interestedIn.isEmpty() || candidate.gender in me.interestedIn,
        candidate.interestedIn.isEmpty() || me.gender in candidate.interestedIn,
        AgeUtil.calculateAge(candidate.birthDate) in me.minAge..me.maxAge,
        AgeUtil.calculateAge(me.birthDate) in candidate.minAge..candidate.maxAge,
        distance != null && distance <= minOf(me.maxDistanceKm, candidate.maxDistanceKm)
    )
    return criteria.count { it }
}
