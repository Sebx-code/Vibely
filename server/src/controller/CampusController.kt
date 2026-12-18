package com.sebxcode.vibely.server.controller

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.utils.io.*
import kotlinx.io.readByteArray
import java.util.UUID
import com.sebxcode.vibely.api.*
import com.sebxcode.vibely.server.config.RequestWindow
import com.sebxcode.vibely.server.exception.*
import com.sebxcode.vibely.server.integration.supabase.CampusGateway
import com.sebxcode.vibely.server.service.CampusService

private fun tooLarge(): Nothing = throw BusinessException(413, "payload_too_large", "Requête trop volumineuse.")
private const val MAX_JSON_BYTES = 64 * 1024
private val requestJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

private suspend inline fun <reified T> ApplicationCall.receiveJson(): T {
    if ((request.contentLength() ?: 0L) > MAX_JSON_BYTES) tooLarge()
    if (!request.contentType().match(ContentType.Application.Json)) {
        throw BusinessException(415, "unsupported_media_type", "Contenu JSON requis.")
    }
    // Bound the actual stream even when Content-Length is absent.
    val bytes = receiveChannel().readBuffer(MAX_JSON_BYTES + 1L).readByteArray()
    if (bytes.size > MAX_JSON_BYTES) tooLarge()
    val text = try {
        bytes.decodeToString(throwOnInvalidSequence = true)
    } catch (_: java.nio.charset.CharacterCodingException) {
        throw ValidationException("Encodage UTF-8 invalide.")
    }
    return requestJson.decodeFromString<T>(text)
}

private suspend fun ApplicationCall.image(): ByteArray {
    val bytes = receiveChannel().readBuffer(5L*1024*1024+1).readByteArray()
    require(bytes.size in 1..5*1024*1024)
    return bytes
}
private fun ApplicationCall.id(key: String="id") = UUID.fromString(requireNotNull(parameters[key]))
private fun ApplicationCall.cursor(key: String) = request.queryParameters[key]?.let(UUID::fromString)
private suspend fun ApplicationCall.done() = respond(HttpStatusCode.NoContent)

internal fun Route.campusRoutes(service: CampusService, auth: CampusGateway) {
    val guide = com.sebxcode.vibely.server.service.HelpService("""
        # Vérification de l’âge
        Vibely est ouvert aux 18–35 ans. Tu peux lire le fil dès la création de ton profil. Pour participer, envoie une photo d’un justificatif officiel avec ta date de naissance visible. Masque les autres données. En cas de refus, consulte le motif avant de réessayer.
        # Cercles privés
        Crée un cercle et invite tes potes. Seuls les membres qui ont accepté accèdent au fil privé. Dans Membres, tu peux quitter le cercle. Si tu es propriétaire, transfère le cercle à un autre membre avant de partir.
        # Messages et amis
        Envoie une demande depuis Explorer. La discussion est disponible après acceptation. Bloquer une personne interrompt les échanges.
        # Publications
        Dans Créer, écris un texte ou ajoute une photo. Le bouton Signaler transmet le contenu à la modération.
    """.trimIndent())
    val guideEn = com.sebxcode.vibely.server.service.HelpService("""
        # Age verification
        Vibely is for people aged 18 to 35. You can read the feed right away. To participate, upload a photo of an official document showing your date of birth. Cover all other details.
        # Private circles
        Create a circle and invite your friends. Only members who accepted can read the private feed. Open Members to leave. If you own the circle, transfer ownership to another member first.
        # Messages and friends
        Send a friend request in Explore. You can chat after acceptance. Blocking someone ends the conversation.
        # Posts and photos
        In Create, write a post or add a photo. Report sends the post to the moderation team.
    """.trimIndent())
    fun ApplicationCall.english() = request.headers[HttpHeaders.AcceptLanguage]?.startsWith("en", ignoreCase = true) == true
    val writes = RequestWindow(75)
    val exports = RequestWindow(3)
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
            val question = call.receiveJson<HelpRequest>().question.trim()
            require(question.length in 1..300)
            val english = call.english()
            val passages = (if (english) guideEn else guide).retrieve(question)
            val summary = if (passages.isEmpty()) {
                if (english) "Try asking about verification, circles or messages." else "Essaie une question sur la vérification, les cercles ou les messages."
            } else if (english) "Here’s what I found." else "Voici ce que j’ai trouvé."
            call.respond(HelpResponse(summary, false, passages.map { HelpSource(it.id, it.title, it.excerpt) }))
        }
        post("/recommendations") {
            val user = call.actor()
            val request = call.receiveJson<RecommendationRequest>()
            val query = request.question.trim()
            require(query.length in 1..80)
            val page = service.explore(user,request.cursor?.let(UUID::fromString),query)
            call.respond(RecommendationResponse(page.profiles,
                HelpResponse(if (call.english()) "Profiles interested in “$query”." else "Profils qui partagent ton intérêt pour « $query ».",false,emptyList()),page.nextCursor))
        }
        delete("/users/me") { service.deleteAccount(call.actor()); call.done() }
        get("/users/me") { call.respond(service.me(call.actor())) }
        get("/users/me/export") {
            val actor = call.actor()
            if (!exports.accept(actor.toString())) throw TooManyRequestsException()
            val document = service.exportAccount(actor)
            call.response.header(HttpHeaders.ContentDisposition,"attachment; filename=Vibely-donnees.json")
            call.respondText(document, ContentType.Application.Json)
        }
        post("/users") { service.register(call.actor(),call.receiveJson()); call.respond(HttpStatusCode.Created) }
        put("/users/me") { service.edit(call.actor(),call.receiveJson()); call.done() }
        put("/users/me/interests") { service.interests(call.actor(),call.receiveJson()); call.done() }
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
        get("/age-verification") { call.respond(service.verification(call.actor())) }
        post("/age-verification") { call.respond(HttpStatusCode.Created,service.submit(call.actor(),call.image())) }
        route("/admin") {
            get("/verifications") { call.respond(service.pending(call.actor())) }
            get("/verifications/{uid}/proof/{version}") {
                call.respondBytes(service.proof(call.actor(),call.id("uid"),call.id("version")),ContentType.Image.JPEG)
            }
            post("/verifications/{uid}/decision") {
                call.respond(service.decide(call.actor(),call.id("uid"),call.receiveJson()))
            }
            get("/overview") { call.respond(service.overview(call.actor())) }
            get("/audit") { call.respond(service.audit(call.actor())) }
            get("/reports") { call.respond(service.reports(call.actor())) }
            post("/reports/{id}/resolve") { service.resolve(call.actor(),call.id(),call.receiveJson()); call.done() }
            get("/sanctions") { call.respond(service.sanctions(call.actor())) }
            post("/sanctions/{id}/lift") { service.lift(call.actor(),call.id()); call.done() }
        }
        get("/feed") { call.respond(service.feed(call.actor(),null,call.cursor("before"))) }
        get("/feed/saved") { call.respond(service.savedFeed(call.actor(),call.cursor("before"))) }
        get("/feed/{id}") { call.respond(service.publicPost(call.actor(),call.id())) }
        put("/feed/{id}/saved") { service.setPostSaved(call.actor(),call.id(),true); call.done() }
        delete("/feed/{id}/saved") { service.setPostSaved(call.actor(),call.id(),false); call.done() }
        post("/feed") { call.respond(HttpStatusCode.Created,service.publish(call.actor(),null,call.receiveJson<NewPost>())) }
        get("/photos/post/{id}/{position}") {
            call.respondBytes(service.albumPhoto(call.actor(),call.id(),
                requireNotNull(call.parameters["position"]?.toIntOrNull())),ContentType.Image.JPEG)
        }
        post("/feed/album") {
            val actor = call.actor()
            val limit = MAX_ALBUM_BYTES + MAX_ALBUM_HEADER
            val bytes = call.receiveChannel().readBuffer(limit.toLong()+1).readByteArray()
            require(bytes.size <= limit)
            call.respond(HttpStatusCode.Created,service.publishAlbum(actor,bytes))
        }
        get("/feed/{id}/video") {
            call.response.header("X-Content-Type-Options","nosniff")
            call.respondBytes(service.video(call.actor(),call.id()), ContentType.parse("video/mp4"))
        }
        post("/feed/video") {
            val actor = call.actor()
            require(call.request.contentType().withoutParameters() == ContentType.parse("video/mp4"))
            val caption = call.request.headers["X-Post-Caption"].orEmpty().decodeURLQueryComponent(plusIsSpace = true)
            val sensitive = call.request.headers["X-Post-Sensitive"]?.toBooleanStrict() ?: false
            val bytes = call.receiveChannel().readBuffer(com.sebxcode.vibely.server.service.MAX_POST_VIDEO.toLong()+1).readByteArray()
            call.respond(HttpStatusCode.Created,service.publishVideo(actor,NewPost(caption,sensitive),bytes))
        }
        post("/feed/photo") {
            val actor = call.actor()
            val caption = call.request.headers["X-Post-Caption"].orEmpty().decodeURLQueryComponent()
            val alt = call.request.headers["X-Post-Alt"]?.let {
                runCatching { it.decodeURLQueryComponent(plusIsSpace = true) }
                    .getOrElse { throw ValidationException("Description de l’image invalide.") }
            }
            val sensitive = call.request.headers["X-Post-Sensitive"]?.let {
                it.toBooleanStrictOrNull() ?: throw ValidationException("Indicateur de contenu sensible invalide.")
            } ?: false
            call.respond(HttpStatusCode.Created,service.publish(actor,null,NewPost(caption,sensitive),call.image(),alt))
        }
        post("/feed/{id}/reaction") { service.react(call.actor(),call.id()); call.done() }
        get("/feed/{id}/comments") { call.respond(service.comments(call.actor(),call.id())) }
        post("/feed/{id}/comments") { service.comment(call.actor(),call.id(),call.receiveJson<NewComment>()); call.done() }
        post("/feed/{id}/report") { service.report(call.actor(),call.id(),call.receiveJson<NewPost>().text,true); call.done() }
        get("/circles") { call.respond(service.circles(call.actor())) }
        post("/circles") { call.respond(HttpStatusCode.Created,service.createCircle(call.actor(),call.receiveJson())) }
        get("/circles/{id}/feed") { call.respond(service.feed(call.actor(),call.id(),call.cursor("before"))) }
        post("/circles/{id}/feed") { call.respond(HttpStatusCode.Created,service.publish(call.actor(),call.id(),call.receiveJson<NewPost>())) }
        post("/circles/{id}/invite/{uid}") { service.invite(call.actor(),call.id(),call.id("uid")); call.done() }
        post("/circles/{id}/accept") { service.join(call.actor(),call.id()); call.done() }
        post("/circles/{id}/decline") { service.decline(call.actor(),call.id()); call.done() }
        delete("/circles/{id}/membership") { service.leave(call.actor(),call.id()); call.done() }
        get("/circles/{id}/members") { call.respond(service.members(call.actor(),call.id())) }
        delete("/circles/{id}/invitations/{uid}") {
            service.removeFromCircle(call.actor(),call.id(),call.id("uid"),invitation=true); call.done()
        }
        delete("/circles/{id}/members/{uid}") {
            service.removeFromCircle(call.actor(),call.id(),call.id("uid"),invitation=false); call.done()
        }
        put("/circles/{id}/members/{uid}/role") {
            service.changeRole(call.actor(),call.id(),call.id("uid"),call.receiveJson()); call.done()
        }
        get("/discovery") { call.respond(service.explore(call.actor(),call.cursor("cursor"),call.request.queryParameters["interest"])) }
        get("/friends/requests") { call.respond(service.requests(call.actor())) }
        post("/friends/{uid}") { service.friend(call.actor(),call.id("uid"),false); call.done() }
        post("/friends/{uid}/accept") { service.friend(call.actor(),call.id("uid"),true); call.done() }
        post("/blocks") { service.block(call.actor(),UUID.fromString(call.receiveJson<BlockRequest>().blockedId)); call.done() }
        post("/reports") {
            val user = call.actor()
            val body = call.receiveJson<ReportRequest>()
            service.report(user,UUID.fromString(body.reportedId),listOfNotNull(body.reason,body.details).joinToString(" • "),false)
            call.done()
        }
        put("/matches/{id}/unmatch") { service.disconnect(call.actor(),call.id()); call.done() }
        get("/conversations") { call.respond(service.chats(call.actor())) }
        get("/conversations/{id}/messages") { call.respond(service.messages(call.actor(),call.id())) }
        post("/conversations/{id}/messages") { call.respond(HttpStatusCode.Created,service.send(call.actor(),call.id(),call.receiveJson())) }
        chatAttachmentRoutes(service) { actor() }
        put("/conversations/{id}/messages/{mid}/read") { service.read(call.actor(),call.id(),call.id("mid")); call.done() }
        post("/push") { service.setPush(call.actor(),call.receiveJson()); call.done() }
        get("/notifications") { call.respond(service.notifications(call.actor())) }
        put("/notifications/read") { service.markNoticesRead(call.actor(),call.receiveJson()); call.done() }
    }
}
