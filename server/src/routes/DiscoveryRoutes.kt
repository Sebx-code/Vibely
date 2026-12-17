package com.sebxcode.vibely.server.routes

import com.google.cloud.firestore.FieldPath
import com.sebxcode.vibely.server.config.FirebaseService
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.api.*
import com.sebxcode.vibely.server.models.User
import com.sebxcode.vibely.server.plugins.authenticateStudent
import com.sebxcode.vibely.server.repositories.*
import com.sebxcode.vibely.server.utils.*
import kotlin.math.ceil

/** Returns only public fields; precise coordinates and birthdays never leave this route. */
fun Route.discoveryRoutes() {
    get("/api/discovery") {
        val uid = authenticateStudent() ?: return@get
        call.respond(discover(uid,call.request.queryParameters["cursor"],call.request.queryParameters["interest"]))
    }
}

suspend fun discover(uid: String, cursor: String? = null, category: String? = null): DiscoveryResponse {
    val users = UserRepository()
    val blocks = BlockRepository()
    val swipes = SwipeRepository()
    val matches = MatchRepository()
    val me = users.getUser(uid) ?: throw NoSuchElementException("Create your profile first")
    if (!me.isActive || !isAdult(me)) return DiscoveryResponse(emptyList())
    require(cursor == null || (cursor.length <= 128 && '/' !in cursor)) { "Invalid cursor" }
    require(category == null || category.length <= 80) { "Invalid interest" }

    val excluded = blocks.getExcludedUsers(uid) + swipes.getSwipedUsers(uid) +
        matches.getMatchesForUser(uid).flatMap { listOf(it.user1Id, it.user2Id) } + uid
    val ranked = mutableListOf<Pair<Int, DiscoveryProfile>>()
    var after = cursor
    do {
        val documents = withContext(Dispatchers.IO) {
            var query = FirebaseService.firestore.collection("users").orderBy(FieldPath.documentId()).limit(30)
            after?.let { query = query.startAfter(it) }
            query.get().get().documents
        }
        for (doc in documents) {
            val candidate = User.fromMap(doc.data, doc.id)
            if (candidate.uid in excluded || !eligibleForDiscovery(me, candidate)) continue
            val interests = users.getInterests(candidate.uid)
            if (category != null && category !in interests) continue
            val distance = discoveryDistance(me, candidate)
            val photos = users.getUserPhotos(candidate.uid)
            val profile = DiscoveryProfile(UserResponse(candidate.uid, candidate.displayName,
                AgeUtil.calculateAge(candidate.birthDate), candidate.gender, candidate.bio,
                photos.map { PhotoResponse(it.id, it.storagePath, it.displayOrder, it.isPrimary) }, interests,
                candidate.isVerified), distance?.let { ceil(it).toInt() })
            ranked += preferenceScore(me, candidate, distance) to profile
        }
        after = if (documents.size == 30) documents.last().id else null
    } while (ranked.isEmpty() && after != null)

    val ordered = ranked.sortedWith(compareByDescending<Pair<Int, DiscoveryProfile>> { it.first }
        .thenBy { it.second.distanceKm ?: Int.MAX_VALUE })
    return DiscoveryResponse(ordered.map { it.second }, after)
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
