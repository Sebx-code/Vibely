package com.sebxcode.vibely.server.routes
import io.ktor.server.routing.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.http.*
import kotlinx.coroutines.CancellationException
import com.sebxcode.vibely.api.*
import com.sebxcode.vibely.server.help.LocalHelp
import com.sebxcode.vibely.server.help.HelpService
import com.sebxcode.vibely.server.plugins.authenticateFirebase
import com.sebxcode.vibely.server.plugins.authenticateStudent
fun Route.helpRoutes() {
    post("/api/help") {
        authenticateFirebase() ?: return@post
        val request=call.receive<HelpRequest>()
        require(request.question.trim().length in 3..500) {"Posez une question de 3 à 500 caractères."}
        try {call.respond(LocalHelp.service.answer(request.question))}
        catch(e: CancellationException) {throw e}
        catch(e: Exception) {call.respond(HttpStatusCode.ServiceUnavailable,ApiError("help_unavailable","L’assistant est indisponible. Réessayez dans quelques instants."))}
    }
    post("/api/recommendations") {
        val uid=authenticateStudent() ?: return@post
        val request=call.receive<RecommendationRequest>()
        require(request.question.trim().length in 3..500) {"Recherche de 3 à 500 caractères requise."}
        val page=discover(uid,request.cursor)
        // Rank only candidates already authorized by the discovery rules.
        val ranked=rankProfiles(request.question,page.profiles)
        val sources=ranked.map {HelpSource(it.user.uid,it.user.displayName,
            "Bio : ${it.user.bio.orEmpty()}. Intérêts : ${it.user.interests.joinToString()}")}
        val explanation=try {LocalHelp.explain(request.question,sources)}
            catch(e: CancellationException) {throw e}
            catch(_: Exception) {HelpResponse("Voici les profils qui correspondent à votre recherche.",false,sources)}
        call.respond(RecommendationResponse(ranked,explanation,page.nextCursor,page.locationRequired))
    }

}

fun rankProfiles(question: String, profiles: List<DiscoveryProfile>): List<DiscoveryProfile> {
    // Each profile is independently retrieved, so untrusted bio headings cannot create sources.
    return profiles.map {profile ->
        val corpus="# Profil\n${profile.user.bio.orEmpty().replace('\n',' ')} ${profile.user.interests.joinToString(" ")}"
        profile to HelpService(corpus).score(question)
    }.filter {it.second>0}.sortedByDescending {it.second}.map {it.first}.take(5)
}
