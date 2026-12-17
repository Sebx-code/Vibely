package com.sebxcode.vibely.server.service

import com.sebxcode.vibely.server.dto.HelpResponse
import com.sebxcode.vibely.server.dto.HelpSource
import com.sebxcode.vibely.server.dto.RecommendationResponse


import kotlinx.coroutines.CancellationException
import com.sebxcode.vibely.server.dto.DiscoveryProfile
import com.sebxcode.vibely.server.integration.AnswerGenerator
import com.sebxcode.vibely.server.request.RecommendationRequest

fun interface ProfileRanker {
    suspend fun rank(question: String, candidates: List<DiscoveryProfile>): List<String>
}

class RecommendationService(
    private val discovery: DiscoveryService,
    private val generator: AnswerGenerator?,
    private val ranker: ProfileRanker = ProfileRanker { question, page -> rankProfiles(question, page).map { it.user.uid } }
) {
    suspend fun search(uid: String, request: RecommendationRequest): RecommendationResponse {
        val page = discovery.discover(uid, request.cursor)
        val candidates = page.profiles.associateBy { it.user.uid }
        val ranked = try {
            ranker.rank(request.question, page.profiles).distinct().mapNotNull(candidates::get).take(5)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { rankProfiles(request.question, page.profiles) }
        val sources = ranked.map { HelpSource(it.user.uid, it.user.displayName,
            "Bio : ${it.user.bio.orEmpty()}. Intérêts : ${it.user.interests.joinToString()}") }
        val fallback = if (sources.isEmpty()) "Aucun profil correspondant dans cette page."
            else "Profils classés selon les mots de votre recherche présents dans leur bio et leurs intérêts."
        val answer = if (generator == null || sources.isEmpty()) HelpResponse(fallback, false, sources)
            else try { HelpResponse(generator.generate(request.question, sources), true, sources) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { HelpResponse(fallback, false, sources) }
        return RecommendationResponse(ranked, answer, page.nextCursor, page.locationRequired)
    }
}

fun rankProfiles(question: String, profiles: List<DiscoveryProfile>): List<DiscoveryProfile> {
    // Each profile is independently retrieved, so untrusted bio headings cannot create sources.
    return profiles.map {profile ->
        val corpus="# Profil\n${profile.user.bio.orEmpty().replace('\n',' ')} ${profile.user.interests.joinToString(" ")}"
        profile to HelpService(corpus).score(question)
    }.filter {it.second>0}.sortedByDescending {it.second}.map {it.first}.take(5)
}
