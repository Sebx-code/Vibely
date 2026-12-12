package org.example.tinder.server.controller

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.utils.io.*
import kotlinx.io.readByteArray
import java.util.UUID
import org.example.tinder.api.*
import org.example.tinder.server.config.RequestWindow
import org.example.tinder.server.exception.*
import org.example.tinder.server.integration.supabase.CampusGateway
import org.example.tinder.server.service.CampusService

private suspend fun ApplicationCall.image(): ByteArray {
    val bytes = receiveChannel().readBuffer(5L*1024*1024+1).readByteArray()
    require(bytes.size in 1..5*1024*1024)
    return bytes
}
private fun ApplicationCall.id(key: String="id") = UUID.fromString(requireNotNull(parameters[key]))
private fun ApplicationCall.cursor(key: String) = request.queryParameters[key]?.let(UUID::fromString)
private suspend fun ApplicationCall.done() = respond(HttpStatusCode.NoContent)

internal fun Route.campusRoutes(service: CampusService, auth: CampusGateway) {
    val guide = org.example.tinder.server.service.HelpService("""
        # Vérification étudiante
        Envoyez une photo nette de votre justificatif étudiant. Après un refus, consultez le motif puis renvoyez une image lisible.
        # Cercles privés
        Créez un cercle puis invitez des étudiants par leur nom. Seuls les membres qui ont accepté accèdent au fil privé.
        # Messages et amis
        Envoyez une demande depuis Explorer. La discussion est disponible après acceptation. Bloquer une personne interrompt les échanges.
        # Publications
        Dans Créer, écrivez un texte ou ajoutez une photo. Le bouton Signaler transmet le contenu à la modération.
    """.trimIndent())
    val writes = RequestWindow(75)
    suspend fun ApplicationCall.actor(): UUID {
        response.header(HttpHeaders.CacheControl,"private, no-store")
        val bearer = request.headers[HttpHeaders.Authorization]?.takeIf { it.startsWith("Bearer ") }?.substring(7)
            ?: throw UnauthorizedException()
        val user = auth.identify(bearer)
        if(request.httpMethod!=HttpMethod.Get && !writes.accept(user.toString())) throw TooManyRequestsException()
        return user
    }
    route("/api") {
        post("/help") {
            call.actor()
            val question = call.receive<HelpRequest>().question.trim()
            require(question.length in 1..300)
            call.respond(guide.answer(question))
        }
        post("/recommendations") {
            val user = call.actor()
            val request = call.receive<RecommendationRequest>()
            val query = request.question.trim()
            require(query.length in 1..80)
            val page = service.explore(user,request.cursor?.let(UUID::fromString),query)
            call.respond(RecommendationResponse(page.profiles,
                HelpResponse("Étudiants ayant indiqué le centre d’intérêt « $query ».",false,emptyList()),page.nextCursor))
        }
        delete("/users/me") { service.deleteAccount(call.actor()); call.done() }
        get("/users/me") { call.respond(service.me(call.actor())) }
        post("/users") { service.register(call.actor(),call.receive()); call.respond(HttpStatusCode.Created) }
        put("/users/me") { service.edit(call.actor(),call.receive()); call.done() }
        put("/users/me/interests") { service.interests(call.actor(),call.receive()); call.done() }
        post("/users/me/photos/upload") {
            val params = call.request.queryParameters
            call.respond(HttpStatusCode.Created,service.addPhoto(call.actor(),call.image(),
                requireNotNull(params["displayOrder"]?.toIntOrNull()),requireNotNull(params["isPrimary"]?.toBooleanStrictOrNull())))
        }
        put("/users/me/photos/{id}/primary") { service.primary(call.actor(),call.id()); call.done() }
        delete("/users/me/photos/{id}") { service.deletePhoto(call.actor(),call.id()); call.done() }
        get("/photos/{kind}/{id}") {
            val kind = call.parameters["kind"]
            require(kind=="avatar" || kind=="post")
            call.respondBytes(service.photo(call.actor(),call.id(),kind=="avatar"),ContentType.Image.JPEG)
        }
        get("/student-verification") { call.respond(service.verification(call.actor())) }
        post("/student-verification") { call.respond(HttpStatusCode.Created,service.submit(call.actor(),call.image())) }
        route("/admin") {
            get("/verifications") { call.respond(service.pending(call.actor())) }
            get("/verifications/{uid}/proof/{version}") {
                call.respondBytes(service.proof(call.actor(),call.id("uid"),call.id("version")),ContentType.Image.JPEG)
            }
            post("/verifications/{uid}/decision") {
                call.respond(service.decide(call.actor(),call.id("uid"),call.receive()))
            }
            get("/overview") { call.respond(service.overview(call.actor())) }
            get("/audit") { call.respond(service.audit(call.actor())) }
            get("/reports") { call.respond(service.reports(call.actor())) }
            post("/reports/{id}/resolve") { service.resolve(call.actor(),call.id(),call.receive<ResolveReport>().remove); call.done() }
        }
        get("/feed") { call.respond(service.feed(call.actor(),null,call.cursor("before"))) }
        post("/feed") { call.respond(HttpStatusCode.Created,service.publish(call.actor(),null,call.receive<NewPost>().text)) }
        post("/feed/photo") {
            val caption = call.request.headers["X-Post-Caption"].orEmpty().decodeURLQueryComponent()
            call.respond(HttpStatusCode.Created,service.publish(call.actor(),null,caption,call.image()))
        }
        post("/feed/{id}/reaction") { service.react(call.actor(),call.id()); call.done() }
        get("/feed/{id}/comments") { call.respond(service.comments(call.actor(),call.id())) }
        post("/feed/{id}/comments") { service.comment(call.actor(),call.id(),call.receive<NewPost>().text); call.done() }
        post("/feed/{id}/report") { service.report(call.actor(),call.id(),call.receive<NewPost>().text,true); call.done() }
        get("/circles") { call.respond(service.circles(call.actor())) }
        post("/circles") { call.respond(HttpStatusCode.Created,service.createCircle(call.actor(),call.receive())) }
        get("/circles/{id}/feed") { call.respond(service.feed(call.actor(),call.id(),call.cursor("before"))) }
        post("/circles/{id}/feed") { call.respond(HttpStatusCode.Created,service.publish(call.actor(),call.id(),call.receive<NewPost>().text)) }
        post("/circles/{id}/invite/{uid}") { service.invite(call.actor(),call.id(),call.id("uid")); call.done() }
        post("/circles/{id}/accept") { service.join(call.actor(),call.id()); call.done() }
        get("/discovery") { call.respond(service.explore(call.actor(),call.cursor("cursor"),call.request.queryParameters["interest"])) }
        get("/friends/requests") { call.respond(service.requests(call.actor())) }
        post("/friends/{uid}") { service.friend(call.actor(),call.id("uid"),false); call.done() }
        post("/friends/{uid}/accept") { service.friend(call.actor(),call.id("uid"),true); call.done() }
        post("/blocks") { service.block(call.actor(),UUID.fromString(call.receive<BlockRequest>().blockedId)); call.done() }
        post("/reports") {
            val user = call.actor()
            val body = call.receive<ReportRequest>()
            service.report(user,UUID.fromString(body.reportedId),listOfNotNull(body.reason,body.details).joinToString(" • "),false)
            call.done()
        }
        put("/matches/{id}/unmatch") { service.disconnect(call.actor(),call.id()); call.done() }
        get("/conversations") { call.respond(service.chats(call.actor())) }
        get("/conversations/{id}/messages") { call.respond(service.messages(call.actor(),call.id())) }
        post("/conversations/{id}/messages") { call.respond(HttpStatusCode.Created,service.send(call.actor(),call.id(),call.receive())) }
        put("/conversations/{id}/messages/{mid}/read") { service.read(call.actor(),call.id(),call.id("mid")); call.done() }
    }
}
