package com.sebxcode.vibely.server.controller

import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import java.sql.DriverManager
import java.util.UUID
import kotlin.test.*
import org.junit.jupiter.api.Assumptions.assumeTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*
import com.sebxcode.vibely.api.ActivityNotice
import com.sebxcode.vibely.api.CircleDto
import com.sebxcode.vibely.api.CommunityPost
import com.sebxcode.vibely.api.MessageResponse
import com.sebxcode.vibely.server.repository.CampusDatabase
import com.sebxcode.vibely.server.service.ActivityPush
import com.sebxcode.vibely.server.service.PushResult
import com.sebxcode.vibely.server.integration.supabase.CampusGateway
import com.sebxcode.vibely.server.campusModule

/** End-to-end checks against an isolated PostgreSQL database started by tests/vibely/ktor.sh. */
class CampusIntegrationTest {
    private val url = System.getenv("VIBELY_TEST_DB_URL")
    private val password = System.getenv("VIBELY_TEST_DB_PASSWORD")

    @Test fun circleRolesAndRevocationAreEnforcedOnEveryRoute() {
        assumeTrue(!url.isNullOrBlank() && !password.isNullOrBlank(), "Run tests/vibely/ktor.sh")
        val owner = UUID.randomUUID()
        val manager = UUID.randomUUID()
        val member = UUID.randomUUID()
        val guest = UUID.randomUUID()
        val users = listOf(owner,manager,member,guest).joinToString(",") { "'$it'" }
        fun sql(query: String) {
            DriverManager.getConnection(url,"postgres",password).use { db ->
                db.createStatement().use { it.executeUpdate(query) }
            }
        }
        sql("insert into auth.users(id) select unnest(array[$users]::uuid[])")
        val circle = UUID.randomUUID()
        val database = CampusDatabase(requireNotNull(url),"postgres",requireNotNull(password))
        try {
            sql("insert into private.profiles(id,name,birth_date) select id,'Membre','2000-01-01' from auth.users where id in ($users)")
            sql("""insert into private.verifications(user_id,status,kind,expires_at)
                select id,'VERIFIED','AGE',now()+interval '1 year' from private.profiles where id in ($users)""")
            sql("insert into private.circles(id,name) values('$circle','Entre potes')")
            sql("insert into private.circle_members(circle_id,user_id,role) values('$circle','$owner','OWNER')")
            testApplication {
                application { campusModule(database, FakeCampusGateway()) }
                val root = "/api/circles/$circle"
                suspend fun checkAs(actor: UUID, verb: HttpMethod, route: String, status: Int = 204, body: String? = null): String {
                    val response = client.request(if(route.startsWith("/api/")) route else root+route) {
                        method = verb
                        header(HttpHeaders.Authorization,"Bearer $actor")
                        if(body != null) { contentType(ContentType.Application.Json); setBody(body) }
                    }
                    val result = response.bodyAsText()
                    assertEquals(status,response.status.value,"$verb $route $result")
                    return result
                }
                val post = HttpMethod.Post
                val delete = HttpMethod.Delete
                val get = HttpMethod.Get
                suspend fun role(actor: UUID, person: UUID, role: String, status: Int = 204) =
                    checkAs(actor,HttpMethod.Put,"/members/$person/role",status,"""{"role":"$role"}""")
                checkAs(owner,delete,"/membership",409)
                checkAs(owner,post,"/invite/$manager")
                checkAs(manager,get,"/members",403)
                checkAs(manager,post,"/decline")
                checkAs(manager,post,"/accept",403)
                assertEquals("[]",checkAs(manager,get,"/api/notifications",200))
                checkAs(owner,post,"/invite/$manager")
                checkAs(manager,post,"/accept")
                checkAs(manager,post,"/decline",403)
                checkAs(manager,post,"/invite/$member",403)
                role(manager,manager,"ADMIN",403)
                role(owner,manager,"INVALID",400)
                role(owner,manager,"ADMIN")
                checkAs(manager,delete,"/members/$owner",403)
                checkAs(manager,post,"/invite/$guest")
                checkAs(manager,delete,"/invitations/$guest")
                checkAs(guest,post,"/accept",403)
                checkAs(manager,post,"/invite/$member")
                checkAs(member,post,"/accept")
                checkAs(manager,delete,"/invitations/$member",409)
                checkAs(manager,post,"/invite/$guest")
                assertFalse(checkAs(member,get,"/members",200).contains(guest.toString()))
                assertContains(checkAs(manager,get,"/members",200),guest.toString())
                role(owner,manager,"MEMBER")
                checkAs(guest,post,"/accept",403)
                role(owner,manager,"ADMIN")
                val publication = Json.decodeFromString<CommunityPost>(checkAs(owner,post,"/feed",201,"""{"text":"Privé"}"""))
                checkAs(member,get,"/feed",200)
                checkAs(manager,delete,"/members/$member")
                checkAs(member,get,"/members",403)
                checkAs(member,get,"/feed",403)
                checkAs(member,post,"/feed",403,"""{"text":"Texte"}""")
                checkAs(member,get,"/api/feed/"+publication.id+"/comments",404)
                checkAs(member,post,"/api/feed/"+publication.id+"/reaction",404)
                checkAs(owner,post,"/invite/$guest")
                checkAs(guest,post,"/api/blocks",204,"""{"blockedId":"$owner"}""")
                checkAs(guest,post,"/accept",403)
                assertEquals("[]",checkAs(guest,get,"/api/circles",200))
                // Two taps from different sessions must not both transfer the same circle.
                val transfers = coroutineScope {
                    List(2) {
                        async {
                            client.put("$root/members/$manager/role") {
                                header(HttpHeaders.Authorization,"Bearer $owner")
                                contentType(ContentType.Application.Json)
                                setBody("""{"role":"OWNER"}""")
                            }.status.value
                        }
                    }.map { it.await() }
                }
                assertEquals(listOf(204,403),transfers.sorted())
                role(owner,manager,"MEMBER",403)
                checkAs(manager,delete,"/membership",409)
                checkAs(owner,delete,"/membership")
                checkAs(owner,get,"/feed",403)
                assertContains(checkAs(manager,get,"/members",200),"OWNER")
            }
        } finally {
            database.close()
            sql("delete from private.circles where id='$circle'")
            sql("delete from auth.users where id in ($users)")
        }
    }

    @Test fun inboxListsOnlyLiveActivityAndReadMarkersBelongToTheirRecipient() {
        assumeTrue(!url.isNullOrBlank() && !password.isNullOrBlank(), "Run tests/vibely/ktor.sh")
        val recipient = UUID.randomUUID()
        val contact = UUID.randomUUID()
        val outsider = UUID.randomUUID()
        val reader = UUID.randomUUID()
        val accounts = listOf(recipient, contact, outsider, reader).joinToString(",") { "'$it'" }
        fun write(sql: String) {
            DriverManager.getConnection(url, "postgres", password).use { db ->
                db.createStatement().use { it.executeUpdate(sql) }
            }
        }
        write("insert into auth.users(id) select unnest(array[$accounts]::uuid[])")
        write("""
            insert into private.profiles(id,name,birth_date) values
            ('$recipient','Destinataire','2000-01-01'),('$contact','Contact','2000-01-01'),
            ('$outsider','Autre membre','2000-01-01'),('$reader','Lecteur','2000-01-01')
        """.trimIndent())
        write("""
            insert into private.verifications(user_id,status,kind,expires_at)
            select id,'VERIFIED','AGE',now()+interval '1 year'
            from private.profiles where id in ('$recipient','$contact','$outsider')
        """.trimIndent())
        val database = CampusDatabase(requireNotNull(url), "postgres", requireNotNull(password))
        var createdCircle: UUID? = null
        try {
            testApplication {
                val deliveries = mutableListOf<String>()
                val push = ActivityPush(mapOf("android" to { token ->
                    deliveries.add(token)
                    PushResult.SENT
                }))
                application { campusModule(database, FakeCampusGateway(), push) }
                suspend fun pollPush() {
                    write("update private.activity_push_devices set checked_at=now()-interval '30 seconds'")
                    push.deliver(database, org.slf4j.LoggerFactory.getLogger("test"))
                }
                suspend fun request(method: HttpMethod, path: String, actor: UUID? = recipient, body: String? = null) =
                    client.request(path) {
                        this.method = method
                        if (actor != null) header(HttpHeaders.Authorization, "Bearer $actor")
                        if (body != null) { contentType(ContentType.Application.Json); setBody(body) }
                    }
                suspend fun notices(actor: UUID = recipient): List<ActivityNotice> {
                    val response = request(HttpMethod.Get, "/api/notifications", actor)
                    assertEquals(HttpStatusCode.OK, response.status)
                    assertEquals("private, no-store", response.headers[HttpHeaders.CacheControl])
                    return Json.decodeFromString(response.bodyAsText())
                }
                suspend fun read(vararg ids: String, actor: UUID? = recipient) =
                    request(HttpMethod.Put, "/api/notifications/read", actor, buildJsonObject {
                        put("ids", JsonArray(ids.map { JsonPrimitive(it) }))
                    }.toString()).status
                suspend fun noContent(method: HttpMethod, path: String, actor: UUID = recipient, body: String? = null) {
                    assertEquals(HttpStatusCode.NoContent, request(method, path, actor, body).status)
                }
                suspend fun publish(path: String): CommunityPost {
                    val response = request(HttpMethod.Post, path, body = """{"text":"Texte publié"}""")
                    assertEquals(HttpStatusCode.Created, response.status)
                    return Json.decodeFromString(response.bodyAsText())
                }

                assertEquals(HttpStatusCode.Unauthorized, request(HttpMethod.Get, "/api/notifications", null).status)
                assertEquals(HttpStatusCode.Unauthorized, read(UUID.randomUUID().toString(), actor = null))
                assertEquals(HttpStatusCode.Forbidden, request(HttpMethod.Get, "/api/notifications", reader).status)
                assertEquals(HttpStatusCode.Forbidden, read(UUID.randomUUID().toString(), actor = reader))
                assertEquals(HttpStatusCode.BadRequest, read())
                assertEquals(HttpStatusCode.BadRequest, read("1-2-3-4-5"))
                assertEquals(HttpStatusCode.BadRequest, read(*Array(51) { UUID.randomUUID().toString() }))
                assertTrue(notices().isEmpty())

                suspend fun register(actor: UUID?, platform: String = "android", enable: Boolean = true) =
                    request(HttpMethod.Post, "/api/push", actor,
                        """{"platform":"$platform","token":"aabbccdd","enabled":$enable}""").status
                assertEquals(HttpStatusCode.Unauthorized, register(null))
                assertEquals(HttpStatusCode.Forbidden, register(reader))
                assertEquals(HttpStatusCode.BadRequest, register(recipient, "other"))
                assertEquals(HttpStatusCode.ServiceUnavailable, register(recipient, "ios"))
                assertEquals(HttpStatusCode.NoContent, register(recipient))
                pollPush()
                assertTrue(deliveries.isEmpty())
                noContent(HttpMethod.Post, "/api/friends/$recipient", contact)
                pollPush()
                push.deliver(database, org.slf4j.LoggerFactory.getLogger("test"))
                assertEquals(listOf("aabbccdd"), deliveries)
                assertEquals(HttpStatusCode.NoContent, register(outsider))
                pollPush()
                assertEquals(1, deliveries.size)
                assertEquals(HttpStatusCode.NoContent, register(recipient, enable = false))
                pollPush()
                assertEquals(1, deliveries.size)
                val friend = notices().single()
                assertEquals("FRIEND", friend.kind)
                assertEquals(contact.toString(), friend.targetId)
                assertEquals("Contact", friend.actorName)
                assertFalse(friend.read)
                assertEquals(HttpStatusCode.BadRequest, read(friend.id, friend.id.uppercase()))
                assertEquals(HttpStatusCode.NoContent, read(friend.id, actor = outsider))
                assertTrue(notices(outsider).isEmpty())
                assertFalse(notices().single().read)
                repeat(2) { assertEquals(HttpStatusCode.NoContent, read(friend.id)) }
                assertEquals(friend.copy(read = true), notices().single())
                noContent(HttpMethod.Post, "/api/friends/$contact/accept")
                assertTrue(notices().isEmpty())

                val conversations = request(HttpMethod.Get, "/api/conversations")
                assertEquals(HttpStatusCode.OK, conversations.status)
                val conversationId = Json.parseToJsonElement(conversations.bodyAsText()).jsonArray
                    .single().jsonObject.getValue("id").jsonPrimitive.content
                val messages = "/api/conversations/$conversationId/messages"
                suspend fun send(sender: UUID, key: String): MessageResponse {
                    val response = request(HttpMethod.Post, messages, sender, """{"content":"Corps confidentiel","clientMessageId":"$key"}""")
                    assertEquals(HttpStatusCode.Created, response.status)
                    return Json.decodeFromString(response.bodyAsText())
                }
                send(contact, "inbox-first")
                val latest = send(contact, "inbox-latest")
                send(recipient, "inbox-outgoing")
                val message = notices().single()
                assertEquals("MESSAGE", message.kind)
                assertEquals(latest.id, message.id)
                assertEquals(conversationId, message.targetId)
                assertEquals("Contact", message.actorName)
                val response = request(HttpMethod.Get, "/api/notifications")
                val inboxJson = response.bodyAsText()
                assertFalse(inboxJson.contains("Corps confidentiel"))
                assertEquals(setOf("id", "kind", "targetId", "actorName", "createdAt", "read"),
                    Json.parseToJsonElement(inboxJson).jsonArray.single().jsonObject.keys)
                assertEquals(HttpStatusCode.NoContent, read(message.id))
                assertTrue(notices().single().read)
                val chat = request(HttpMethod.Get, messages)
                assertEquals(HttpStatusCode.OK, chat.status)
                assertNull(Json.decodeFromString<List<MessageResponse>>(chat.bodyAsText()).single { it.id == latest.id }.readAt)
                noContent(HttpMethod.Put, "$messages/${latest.id}/read")
                assertTrue(notices().isEmpty())

                val circle = request(HttpMethod.Post, "/api/circles", contact, """{"name":"Cercle inbox"}""")
                assertEquals(HttpStatusCode.Created, circle.status)
                val circleId = Json.decodeFromString<CircleDto>(circle.bodyAsText()).id
                createdCircle = UUID.fromString(circleId)
                noContent(HttpMethod.Post, "/api/circles/$circleId/invite/$recipient", contact)
                val invite = notices().single()
                assertEquals("CIRCLE", invite.kind)
                assertEquals(circleId, invite.targetId)
                assertEquals("Cercle inbox", invite.actorName)
                noContent(HttpMethod.Post, "/api/circles/$circleId/accept")
                assertTrue(notices().isEmpty())

                val publicPost = publish("/api/feed")
                val circlePost = publish("/api/circles/$circleId/feed")
                for (id in listOf(publicPost.id, circlePost.id)) {
                    noContent(HttpMethod.Post, "/api/feed/$id/reaction", contact)
                    noContent(HttpMethod.Post, "/api/feed/$id/comments", contact, """{"text":"Commentaire confidentiel"}""")
                    noContent(HttpMethod.Post, "/api/feed/$id/reaction")
                    noContent(HttpMethod.Post, "/api/feed/$id/comments", body = """{"text":"Moi-même"}""")
                }
                noContent(HttpMethod.Post, "/api/friends/$recipient", outsider)
                val activity = notices()
                assertEquals(setOf("REACTION", "COMMENT", "FRIEND"), activity.map { it.kind }.toSet())
                assertEquals(3, activity.size)
                assertEquals(activity.map { it.createdAt }.sortedDescending(), activity.map { it.createdAt })
                assertTrue(activity.all { it.createdAt > 0 })
                assertTrue(activity.filter { it.kind != "FRIEND" }.all { it.targetId == publicPost.id && it.actorName == "Contact" })
                assertFalse(request(HttpMethod.Get, "/api/notifications").bodyAsText().contains("Commentaire confidentiel"))
                noContent(HttpMethod.Put, "/api/users/me", contact, """{"isActive":false}""")
                assertEquals(HttpStatusCode.Forbidden, request(HttpMethod.Get, "/api/notifications", contact).status)
                assertEquals("FRIEND", notices().single().kind)
                noContent(HttpMethod.Put, "/api/users/me", contact, """{"isActive":true}""")
                assertEquals(3, notices().size)
                write("update public.posts set hidden=true where id='${UUID.fromString(publicPost.id)}'")
                assertEquals("FRIEND", notices().single().kind)
                send(contact, "inbox-after")
                assertEquals(setOf("MESSAGE", "FRIEND"), notices().map { it.kind }.toSet())
                noContent(HttpMethod.Post, "/api/blocks", contact, """{"blockedId":"$recipient"}""")
                assertEquals("FRIEND", notices().single().kind)
            }
        } finally {
            database.close()
            createdCircle?.let { write("delete from private.circles where id='$it'") }
            write("delete from auth.users where id in ($accounts)")
        }
    }

    @Test fun savedPostsArePrivateAndSharedLinksRecheckPublicVisibility() {
        assumeTrue(!url.isNullOrBlank() && !password.isNullOrBlank(), "Run tests/vibely/ktor.sh")
        val author = UUID.randomUUID()
        val viewer = UUID.randomUUID()
        val reader = UUID.randomUUID()
        val accounts = listOf(author, viewer, reader).joinToString(",") { "'$it'" }
        DriverManager.getConnection(url, "postgres", password).use { db ->
            db.createStatement().use { sql ->
                sql.executeUpdate("insert into auth.users(id) select unnest(array[$accounts]::uuid[])")
                sql.executeUpdate("""
                    insert into private.profiles(id,name,birth_date)
                    select id,'Test member','2000-01-01' from auth.users where id in ($accounts)
                """.trimIndent())
                sql.executeUpdate("""
                    insert into private.verifications(user_id,status,kind,expires_at)
                    values ('$author','VERIFIED','AGE',now()+interval '1 year'),
                           ('$viewer','VERIFIED','AGE',now()+interval '1 year')
                """.trimIndent())
            }
        }
        val database = CampusDatabase(requireNotNull(url), "postgres", requireNotNull(password))
        var createdCircle: UUID? = null
        try {
            testApplication {
                application { campusModule(database, FakeCampusGateway()) }
                suspend fun request(method: HttpMethod, path: String, actor: UUID? = viewer, body: Any? = null,
                                    extraHeaders: Map<String, String> = emptyMap()) = client.request(path) {
                    this.method = method
                    if (actor != null) header(HttpHeaders.Authorization, "Bearer $actor")
                    for ((name, value) in extraHeaders) header(name, value)
                    if (body != null) {
                        contentType(if (path == "/api/feed/video") ContentType.parse("video/mp4") else if (body is ByteArray) ContentType.Image.JPEG else ContentType.Application.Json)
                        setBody(body)
                    }
                }
                suspend fun saved(actor: UUID = viewer, before: String? = null): List<CommunityPost> {
                    val path = if (before == null) "/api/feed/saved" else "/api/feed/saved?before=$before"
                    val response = request(HttpMethod.Get, path, actor)
                    assertEquals(HttpStatusCode.OK, response.status)
                    return Json.decodeFromString(response.bodyAsText())
                }
                suspend fun detail(id: String, actor: UUID = viewer): CommunityPost {
                    val response = request(HttpMethod.Get, "/api/feed/$id", actor)
                    assertEquals(HttpStatusCode.OK, response.status)
                    assertEquals("private, no-store", response.headers[HttpHeaders.CacheControl])
                    return Json.decodeFromString(response.bodyAsText())
                }
                suspend fun bookmark(id: String, expected: HttpStatusCode = HttpStatusCode.NoContent,
                                     actor: UUID = viewer, method: HttpMethod = HttpMethod.Put) {
                    assertEquals(expected, request(method, "/api/feed/$id/saved", actor).status)
                }

                val published = request(HttpMethod.Post, "/api/feed", author, """{"text":"Texte sensible","sensitive":true}""")
                assertEquals(HttpStatusCode.Created, published.status)
                val textPost = Json.decodeFromString<CommunityPost>(published.bodyAsText())
                assertTrue(textPost.sensitive)
                assertFalse(textPost.saved)
                assertEquals(textPost, detail(textPost.id, reader))
                assertEquals(HttpStatusCode.Unauthorized, request(HttpMethod.Get, "/api/feed/${textPost.id}", null).status)
                assertEquals(HttpStatusCode.Unauthorized, request(HttpMethod.Get, "/api/feed/saved", null).status)
                assertEquals(HttpStatusCode.Forbidden, request(HttpMethod.Get, "/api/feed/saved", reader).status)
                bookmark(textPost.id, HttpStatusCode.Forbidden, reader)
                bookmark(textPost.id, HttpStatusCode.Forbidden, reader, HttpMethod.Delete)
                bookmark(textPost.id)
                bookmark(textPost.id)
                assertEquals(listOf(textPost.copy(saved = true)), saved())
                assertEquals(emptyList(), saved(author))
                assertTrue(detail(textPost.id).saved)
                val publicFeed = request(HttpMethod.Get, "/api/feed")
                assertEquals(HttpStatusCode.OK, publicFeed.status)
                assertTrue(Json.decodeFromString<List<CommunityPost>>(publicFeed.bodyAsText()).first { it.id == textPost.id }.saved)
                assertFalse(detail(textPost.id, author).saved)
                assertEquals(HttpStatusCode.NotFound, request(HttpMethod.Get, "/api/feed/saved?before=${textPost.id}", author).status)
                bookmark(textPost.id, method = HttpMethod.Delete)
                bookmark(textPost.id, method = HttpMethod.Delete)
                assertTrue(saved().isEmpty())
                assertFalse(detail(textPost.id).saved)
                bookmark(textPost.id)

                val jpeg = java.io.ByteArrayOutputStream().also {
                    javax.imageio.ImageIO.write(java.awt.image.BufferedImage(16, 16, 1), "jpg", it)
                }.toByteArray()
                val alt = "Vue à l’est + café".repeat(15)
                val photoHeaders = mapOf("X-Post-Caption" to "L%C3%A9gende", "X-Post-Alt" to alt.encodeURLParameter(),
                    "X-Post-Sensitive" to "true")
                for (headers in listOf(
                    photoHeaders + ("X-Post-Alt" to "a".repeat(301)),
                    photoHeaders + ("X-Post-Alt" to "%"),
                    photoHeaders + ("X-Post-Sensitive" to "True")
                )) {
                    assertEquals(HttpStatusCode.BadRequest, request(HttpMethod.Post, "/api/feed/photo", author, jpeg, headers).status)
                }
                fun box(name: String, data: ByteArray) = java.nio.ByteBuffer.allocate(data.size+8)
                    .putInt(data.size+8).put(name.toByteArray()).put(data).array()
                val movie = box("ftyp","isom0000".toByteArray()) +
                    box("moov",box("trak",box("mdia",box("hdlr",ByteArray(8)+"vide".toByteArray())))) +
                    box("mdat",byteArrayOf(1))
                val videoRoute = "/api/feed/video"
                assertEquals(HttpStatusCode.BadRequest,request(HttpMethod.Post,videoRoute,author,jpeg).status)
                assertEquals(HttpStatusCode.BadRequest,request(HttpMethod.Post,videoRoute,author,movie.copyOf(movie.size-1)).status)
                assertEquals(HttpStatusCode.Forbidden,request(HttpMethod.Post,videoRoute,reader,movie).status)
                val gps = "GPS +04.00+009.00".toByteArray()
                val videoResponse = request(HttpMethod.Post,videoRoute,author,movie + box("udta",gps),photoHeaders)
                assertEquals(HttpStatusCode.Created,videoResponse.status)
                val video = Json.decodeFromString<CommunityPost>(videoResponse.bodyAsText())
                assertNull(video.imagePath)
                assertTrue(video.sensitive)
                val stream = requireNotNull(video.videoPath)
                val served = request(HttpMethod.Get,stream,reader)
                assertEquals(HttpStatusCode.OK,served.status)
                assertContentEquals(movie + box("free",ByteArray(gps.size)), served.bodyAsBytes())
                assertEquals(HttpStatusCode.NotFound,request(HttpMethod.Get,"/api/photos/post/${video.id}").status)
                val thread = "/api/feed/${textPost.id}/comments"
                suspend fun discussion() = Json.decodeFromString<List<CommunityPost>>(
                    request(HttpMethod.Get,thread).bodyAsText())
                assertEquals(HttpStatusCode.NoContent,request(HttpMethod.Post,thread,viewer,"""{"text":"Original"}""").status)
                val target = discussion().single()
                val reply = """{"text":"Réponse","replyTo":"${target.id}"}"""
                val mention = """{"text":"Coucou","mentionOf":"${target.id}"}"""
                assertEquals(HttpStatusCode.NotFound,request(HttpMethod.Post,"/api/feed/${video.id}/comments",author,reply).status)
                assertEquals(HttpStatusCode.NoContent,request(HttpMethod.Post,thread,author,reply).status)
                assertEquals(HttpStatusCode.NoContent,request(HttpMethod.Post,thread,author,mention).status)
                val replies = discussion()
                assertEquals(target.text,replies.single { it.text=="Réponse" }.target?.quote)
                val tagged = requireNotNull(replies.single { it.text=="Coucou" }.target)
                assertEquals(target.author,tagged.author)
                assertNull(tagged.quote)
                val alerts = Json.decodeFromString<List<ActivityNotice>>(request(HttpMethod.Get,"/api/notifications").bodyAsText())
                assertEquals(setOf("REPLY","MENTION"),alerts.filter { it.targetId==textPost.id }.map { it.kind }.toSet())
                val albumBytes = com.sebxcode.vibely.api.packAlbum(com.sebxcode.vibely.api.NewPost("", true),
                    listOf(jpeg,jpeg),listOf("Couverture","Détail"))
                val albumRoute = "/api/feed/album"
                assertEquals(HttpStatusCode.Forbidden,request(HttpMethod.Post,albumRoute,reader,albumBytes).status)
                assertEquals(HttpStatusCode.BadRequest,request(HttpMethod.Post,albumRoute,author,albumBytes.dropLast(1).toByteArray()).status)
                val albumResponse = request(HttpMethod.Post,albumRoute,author,albumBytes)
                assertEquals(HttpStatusCode.Created,albumResponse.status)
                val album = Json.decodeFromString<CommunityPost>(albumResponse.bodyAsText())
                assertEquals("Couverture",album.imageAlt)
                assertEquals("Détail",album.extraPhotos.single().alt)
                assertTrue(album.sensitive)
                assertEquals(album,detail(album.id,reader))
                val secondPhoto = album.extraPhotos.single().path
                assertEquals(HttpStatusCode.OK,request(HttpMethod.Get,secondPhoto,reader).status)
                assertEquals(HttpStatusCode.NotFound,request(HttpMethod.Get,secondPhoto.dropLast(1)+"3",reader).status)
                val photo = request(HttpMethod.Post, "/api/feed/photo", author, jpeg, photoHeaders)
                assertEquals(HttpStatusCode.Created, photo.status)
                val photoPost = Json.decodeFromString<CommunityPost>(photo.bodyAsText())
                assertEquals("Légende", photoPost.text)
                assertEquals(alt, photoPost.imageAlt)
                assertTrue(photoPost.sensitive)
                assertNotNull(photoPost.imagePath)
                assertEquals(photoPost, detail(photoPost.id, reader))
                bookmark(photoPost.id)
                assertEquals(listOf(photoPost.id, textPost.id), saved().map { it.id })
                assertEquals(listOf(textPost.id), saved(before = photoPost.id).map { it.id })
                assertTrue(saved(before = textPost.id).isEmpty())

                val circle = request(HttpMethod.Post, "/api/circles", author, """{"name":"Cercle privé"}""")
                assertEquals(HttpStatusCode.Created, circle.status)
                val circleId = Json.decodeFromString<CircleDto>(circle.bodyAsText()).id
                createdCircle = UUID.fromString(circleId)
                val invite = request(HttpMethod.Post, "/api/circles/$circleId/invite/$viewer", author)
                assertEquals(HttpStatusCode.NoContent, invite.status)
                assertEquals(HttpStatusCode.NoContent, request(HttpMethod.Post, "/api/circles/$circleId/accept").status)
                val privateResponse = request(HttpMethod.Post, "/api/circles/$circleId/feed", author,
                    """{"text":"Dans le cercle","sensitive":true}""")
                assertEquals(HttpStatusCode.Created, privateResponse.status)
                val privatePost = Json.decodeFromString<CommunityPost>(privateResponse.bodyAsText())
                assertTrue(privatePost.sensitive)
                val circleFeed = request(HttpMethod.Get, "/api/circles/$circleId/feed")
                assertEquals(HttpStatusCode.OK, circleFeed.status)
                assertEquals(privatePost, Json.decodeFromString<List<CommunityPost>>(circleFeed.bodyAsText()).single())
                for (inaccessible in listOf(privatePost.id, UUID.randomUUID().toString())) {
                    assertEquals(HttpStatusCode.NotFound, request(HttpMethod.Get, "/api/feed/$inaccessible").status)
                    bookmark(inaccessible, HttpStatusCode.NotFound)
                    bookmark(inaccessible, HttpStatusCode.NotFound, method = HttpMethod.Delete)
                    assertEquals(HttpStatusCode.NotFound, request(HttpMethod.Get, "/api/feed/saved?before=$inaccessible").status)
                }

                DriverManager.getConnection(url, "postgres", password).use { db ->
                    db.prepareStatement("update public.posts set hidden=true where id=?").use {
                        it.setObject(1, UUID.fromString(textPost.id))
                        assertEquals(1, it.executeUpdate())
                    }
                }
                assertEquals(listOf(photoPost.id), saved().map { it.id })
                assertEquals(HttpStatusCode.NotFound, request(HttpMethod.Get, "/api/feed/${textPost.id}").status)
                bookmark(textPost.id, HttpStatusCode.NotFound)
                bookmark(textPost.id, HttpStatusCode.NotFound, method = HttpMethod.Delete)

                val block = request(HttpMethod.Post, "/api/blocks", author, """{"blockedId":"$viewer"}""")
                assertEquals(HttpStatusCode.NoContent, block.status)
                assertTrue(saved().isEmpty())
                assertEquals(HttpStatusCode.NotFound, request(HttpMethod.Get, "/api/feed/${photoPost.id}").status)
                assertEquals(HttpStatusCode.NotFound,request(HttpMethod.Get,secondPhoto).status)
                assertEquals(HttpStatusCode.NotFound,request(HttpMethod.Get,stream).status)
                assertFalse(request(HttpMethod.Get,"/api/notifications").bodyAsText().contains(textPost.id))
                bookmark(photoPost.id, HttpStatusCode.NotFound)
                bookmark(photoPost.id, HttpStatusCode.NotFound, method = HttpMethod.Delete)
            }
        } finally {
            database.close()
            DriverManager.getConnection(url, "postgres", password).use { db ->
                createdCircle?.let { id ->
                    db.prepareStatement("delete from private.circles where id=?").use {
                        it.setObject(1, id)
                        it.executeUpdate()
                    }
                }
                db.createStatement().use { it.executeUpdate("delete from auth.users where id in ($accounts)") }
            }
        }
    }

    @Test fun campusFlowsUsePostgresAndGateAccessUntilMembershipAndFriendship() {
        assumeTrue(!url.isNullOrBlank() && !password.isNullOrBlank(), "Run tests/vibely/ktor.sh")
        val alice = UUID.fromString("a1000000-0000-4000-8000-000000000001")
        val bob = UUID.fromString("a1000000-0000-4000-8000-000000000002")
        val reviewer = UUID.fromString("a1000000-0000-4000-8000-000000000003")
        val reader = UUID.fromString("a1000000-0000-4000-8000-000000000004")
        DriverManager.getConnection(url, "postgres", password).use { db ->
            db.createStatement().use { it.executeUpdate("insert into auth.users(id) values ('$alice'),('$bob'),('$reviewer'),('$reader')") }
            db.createStatement().use { it.executeUpdate("insert into private.reviewers(user_id) values ('$reviewer')") }
        }
        val database = CampusDatabase(requireNotNull(url), "postgres", requireNotNull(password))
        try {
            testApplication {
                application { campusModule(database, FakeCampusGateway()) }
                suspend fun request(method: HttpMethod, path: String, uid: UUID, body: Any? = null,
                                   contentType: ContentType = ContentType.Application.Json): HttpResponse =
                    client.request(path) {
                        this.method = method
                        header(HttpHeaders.Authorization, "Bearer $uid")
                        if (body != null) { this.contentType(contentType); setBody(body) }
                    }
                suspend fun ok(method: HttpMethod, path: String, uid: UUID, body: Any? = null,
                              contentType: ContentType = ContentType.Application.Json): HttpResponse {
                    val response = request(method, path, uid, body, contentType)
                    assertTrue(response.status.value in 200..299, "$method $path returned ${response.status}: ${response.bodyAsText()}")
                    return response
                }

                val today = java.time.LocalDate.now(java.time.ZoneId.of("Africa/Douala"))
                for (date in listOf(today.minusYears(18).plusDays(1),today.minusYears(36))) {
                    assertEquals(400, request(HttpMethod.Post, "/api/users", alice,
                        """{"displayName":"Alice Example","birthDate":"$date"}""").status.value)
                }
                ok(HttpMethod.Post, "/api/users", alice, """{"displayName":"Alice Example","birthDate":"2000-01-02"}""")
                ok(HttpMethod.Post, "/api/users", bob, """{"displayName":"Bob Example","birthDate":"2000-02-03"}""")
                assertEquals(HttpStatusCode.Forbidden, request(HttpMethod.Get, "/api/feed", reader).status)
                ok(HttpMethod.Post, "/api/users", reader, """{"displayName":"Reader","birthDate":"2000-02-03"}""")
                ok(HttpMethod.Get, "/api/feed", alice)
                assertEquals(403, request(HttpMethod.Post, "/api/feed", reader, """{"text":"Test"}""").status.value)

                val jpeg = java.io.ByteArrayOutputStream().also {
                    javax.imageio.ImageIO.write(java.awt.image.BufferedImage(16,16,1),"jpg",it)
                }.toByteArray()
                suspend fun submit(uid: UUID): String {
                    ok(HttpMethod.Post,"/api/age-verification",uid,jpeg,ContentType.Image.JPEG)
                    val pending = ok(HttpMethod.Get,"/api/admin/verifications",reviewer).bodyAsText()
                    return Json.parseToJsonElement(pending).jsonArray.single { it.jsonObject["uid"]?.jsonPrimitive?.content==uid.toString() }
                        .jsonObject.getValue("submissionId").jsonPrimitive.content
                }
                assertEquals(403,request(HttpMethod.Get,"/api/admin/verifications",alice).status.value)
                val help = client.post("/api/help") {
                    header(HttpHeaders.Authorization, "Bearer $alice")
                    header(HttpHeaders.AcceptLanguage, "en")
                    contentType(ContentType.Application.Json)
                    setBody("""{"question":"age verification"}""")
                }
                assertContains(help.bodyAsText(), "18 to 35")
                val old = submit(alice)
                ok(HttpMethod.Get, "/api/feed", alice)
                ok(HttpMethod.Post,"/api/admin/verifications/$alice/decision",reviewer,
                    """{"submissionId":"$old","approve":false,"reason":"Flou"}""")
                ok(HttpMethod.Get, "/api/feed", alice)
                for (person in listOf(alice,bob)) {
                    val id = submit(person)
                    val path = "/api/admin/verifications/$person/decision"
                    assertEquals(400,request(HttpMethod.Post,path,reviewer,
                        """{"submissionId":"$id","approve":true,"verifiedBirthDate":"2001-01-02"}""").status.value)
                    val birth = if (person == alice) "2000-01-02" else "2000-02-03"
                    val body = """{"submissionId":"$id","approve":true,"verifiedBirthDate":"$birth"}"""
                    ok(HttpMethod.Post,path,reviewer,body)
                    assertEquals(409,request(HttpMethod.Post,path,reviewer,body).status.value)
                }
                ok(HttpMethod.Post,"/api/feed",alice,"""{"text":"Bienvenue"}""")
                assertContains(ok(HttpMethod.Get,"/api/feed",bob).bodyAsText(),"Bienvenue")
                val postId = Json.parseToJsonElement(ok(HttpMethod.Get,"/api/feed",bob).bodyAsText())
                    .jsonArray.single().jsonObject.getValue("id").jsonPrimitive.content
                ok(HttpMethod.Post,"/api/feed/$postId/reaction",bob)
                ok(HttpMethod.Post,"/api/feed/$postId/comments",bob,"""{"text":"Merci"}""")
                assertContains(ok(HttpMethod.Get,"/api/feed",reader).bodyAsText(),"Bienvenue")
                assertContains(ok(HttpMethod.Get,"/api/feed/$postId/comments",reader).bodyAsText(),"Merci")
                assertEquals(403,request(HttpMethod.Post,"/api/feed/$postId/reaction",reader).status.value)
                assertEquals(403,request(HttpMethod.Post,"/api/feed/$postId/comments",reader,"""{"text":"Test"}""").status.value)
                assertContains(ok(HttpMethod.Get,"/api/feed/$postId/comments",alice).bodyAsText(),"Merci")
                ok(HttpMethod.Post,"/api/feed/$postId/report",bob,"""{"text":"Spam"}""")
                val reportId=Json.parseToJsonElement(ok(HttpMethod.Get,"/api/admin/reports",reviewer).bodyAsText())
                    .jsonArray.single().jsonObject.getValue("id").jsonPrimitive.content
                ok(HttpMethod.Post,"/api/admin/reports/$reportId/resolve",reviewer,"""{"remove":true}""")
                assertEquals("[]",ok(HttpMethod.Get,"/api/feed",bob).bodyAsText().trim())
                assertContains(ok(HttpMethod.Get,"/api/admin/audit",reviewer).bodyAsText(),"HIDE_POST")
                assertContains(ok(HttpMethod.Get,"/api/admin/overview",reviewer).bodyAsText(),"verified")
                val circles = ok(HttpMethod.Get, "/api/circles", alice).bodyAsText()
                assertNotNull(circles)
                val created = ok(HttpMethod.Post, "/api/circles", alice, """{"name":"Test circle","description":"isolated"}""").bodyAsText()
                val circleId = Regex(""""id"\s*:\s*"([0-9a-fA-F-]{36})"""").find(created)?.groupValues?.get(1)
                    ?: error("Circle response omitted id: $created")
                assertTrue(request(HttpMethod.Get, "/api/circles/$circleId/feed", bob).status.value !in 200..299,
                    "Non-member must not read circle feed")
                assertTrue(request(HttpMethod.Get, "/api/circles/$circleId/feed", reviewer).status.value !in 200..299,
                    "Uninvited member must not read circle feed")
                ok(HttpMethod.Post, "/api/circles/$circleId/invite/$bob", alice)
                assertTrue(request(HttpMethod.Get, "/api/circles/$circleId/feed", bob).status.value !in 200..299,
                    "Invitee must not read circle feed before accepting")
                ok(HttpMethod.Post, "/api/circles/$circleId/accept", bob)
                ok(HttpMethod.Post,"/api/circles/$circleId/feed",alice,"""{"text":"Privé"}""")
                assertContains(ok(HttpMethod.Get,"/api/circles/$circleId/feed",bob).bodyAsText(),"Privé")
                assertEquals("[]",ok(HttpMethod.Get,"/api/feed",bob).bodyAsText().trim())

                ok(HttpMethod.Post, "/api/friends/$bob", alice)
                assertEquals("[]",ok(HttpMethod.Get, "/api/conversations", alice).bodyAsText().trim(),
                    "Conversation must remain unavailable before acceptance")
                ok(HttpMethod.Post, "/api/friends/$alice/accept", bob)
                val conversations = ok(HttpMethod.Get, "/api/conversations", alice).bodyAsText()
                val conversationId = Regex(""""id"\s*:\s*"([0-9a-fA-F-]{36})"""").find(conversations)?.groupValues?.get(1)
                    ?: error("Conversation response omitted id: $conversations")
                val message = """{"content":"hello","clientMessageId":"integration-message-1"}"""
                ok(HttpMethod.Post, "/api/conversations/$conversationId/messages", alice, message)
                ok(HttpMethod.Post, "/api/conversations/$conversationId/messages", alice, message)
                val history = "/api/conversations/$conversationId/messages"
                assertEquals(1,Json.parseToJsonElement(ok(HttpMethod.Get,history,bob).bodyAsText()).jsonArray.size)
                // A reviewer without the moderation grant cannot ban an account.
                val reports = "/api/admin/reports"
                val sanctions = "/api/admin/sanctions"
                suspend fun reportBob(): String {
                    ok(HttpMethod.Post, "/api/reports", alice, """{"reportedId":"$bob","reason":"Spam"}""")
                    val report = Json.parseToJsonElement(ok(HttpMethod.Get,reports,reviewer).bodyAsText()).jsonArray.single().jsonObject
                    assertEquals("ACCOUNT",report.getValue("kind").jsonPrimitive.content)
                    assertEquals(bob.toString(),report.getValue("subject").jsonPrimitive.content)
                    return "$reports/" + report.getValue("id").jsonPrimitive.content + "/resolve"
                }
                ok(HttpMethod.Post, "/api/reports", alice, """{"reportedId":"$bob","reason":"Spam"}""")
                assertTrue(Json.parseToJsonElement(ok(HttpMethod.Get,reports,reviewer).bodyAsText()).jsonArray.isEmpty())
                val first = DriverManager.getConnection(url,"postgres",password).use { db ->
                    db.createStatement().use { stmt ->
                        stmt.executeQuery("select id from private.reports where target='$bob' and resolved_at is null").use {
                            check(it.next())
                            "$reports/" + it.getString(1) + "/resolve"
                        }
                    }
                }
                val ban = """{"decision":"BAN"}"""
                assertEquals(403,request(HttpMethod.Post,first,reviewer,ban).status.value)
                assertEquals(403,request(HttpMethod.Get,sanctions,alice).status.value)
                assertEquals(403,request(HttpMethod.Post,first,alice,ban).status.value)
                for (decision in listOf("""{"remove":true}""", """{"remove":false}""", """{"decision":"DISMISS"}""")) {
                    assertEquals(403,request(HttpMethod.Post,first,reviewer,decision).status.value)
                }
                assertEquals(413,request(HttpMethod.Post,first,reviewer," ".repeat(65537)).status.value)
                DriverManager.getConnection(url,"postgres",password).use { db ->
                    db.createStatement().use { it.executeUpdate("update private.reviewers set can_moderate=true where user_id='$reviewer'") }
                }
                for (decision in listOf("SUSPEND","BAN")) {
                    val path = if (decision=="SUSPEND") first else reportBob()
                    assertEquals(400,request(HttpMethod.Post,path,reviewer,"""{"decision":"OTHER"}""").status.value)
                    ok(HttpMethod.Post,path,reviewer,"""{"decision":"$decision"}""")
                    assertEquals(409,request(HttpMethod.Post,path,reviewer,ban).status.value)
                    val status = Json.parseToJsonElement(ok(HttpMethod.Get,"/api/age-verification",bob).bodyAsText()).jsonObject
                    assertEquals("SUSPENDED",status.getValue("status").jsonPrimitive.content)
                    assertEquals(decision,status.getValue("restriction").jsonPrimitive.content)
                    for (resource in listOf("/api/feed","/api/circles","/api/notifications",history)) {
                        assertEquals(403,request(HttpMethod.Get,resource,bob).status.value)
                    }
                    assertEquals(403,request(HttpMethod.Post,history,alice,message).status.value)
                    assertEquals(403,request(HttpMethod.Post,"/api/feed",bob,"""{"text":"Test"}""").status.value)
                    val sanction = Json.parseToJsonElement(ok(HttpMethod.Get,sanctions,reviewer).bodyAsText()).jsonArray.single().jsonObject
                    assertEquals(decision=="BAN",sanction["expiresAt"]?.jsonPrimitive?.contentOrNull==null)
                    val lift = "$sanctions/" + sanction.getValue("id").jsonPrimitive.content + "/lift"
                    assertEquals(403,request(HttpMethod.Post,lift,bob).status.value)
                    ok(HttpMethod.Post,lift,reviewer)
                    assertEquals(409,request(HttpMethod.Post,lift,reviewer).status.value)
                    assertContains(ok(HttpMethod.Get,"/api/age-verification",bob).bodyAsText(),"APPROVED")
                    ok(HttpMethod.Get,history,bob)
                    assertContains(ok(HttpMethod.Get,"/api/admin/audit",reviewer).bodyAsText(),decision)
                }
                ok(HttpMethod.Post, "/api/blocks", alice, """{"blockedId":"$bob"}""")
                assertEquals(403,request(HttpMethod.Get,history,bob).status.value)
                assertEquals(403,request(HttpMethod.Post,history,bob,message).status.value)
            }
        } finally { database.close() }
    }
}

private class FakeCampusGateway : CampusGateway {
    override suspend fun deleteAccount(uid: UUID) = error("Unexpected deletion")
    override val publishableKey = "test-publishable"
    override suspend fun identify(jwt: String): UUID = runCatching { UUID.fromString(jwt) }.getOrElse { error("Unexpected fake token") }
    private val objects = java.util.concurrent.ConcurrentHashMap<String,ByteArray>()
    override suspend fun upload(path: String, bytes: ByteArray) { objects[path] = bytes.copyOf() }
    override suspend fun download(path: String): ByteArray = objects[path] ?: byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xd9.toByte())
    override suspend fun delete(path: String) { objects.remove(path) }
}
