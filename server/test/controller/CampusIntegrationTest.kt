package org.example.tinder.server.controller

import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import java.sql.DriverManager
import java.util.UUID
import kotlin.test.*
import org.junit.jupiter.api.Assumptions.assumeTrue
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*
import org.example.tinder.api.CircleDto
import org.example.tinder.api.CommunityPost
import org.example.tinder.api.MessageResponse
import org.example.tinder.server.repository.CampusDatabase
import org.example.tinder.server.integration.supabase.CampusGateway
import org.example.tinder.server.campusModule

/** End-to-end checks against an isolated PostgreSQL database started by tests/vibely/ktor.sh. */
class CampusIntegrationTest {
    private val url = System.getenv("VIBELY_TEST_DB_URL")
    private val password = System.getenv("VIBELY_TEST_DB_PASSWORD")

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
    override suspend fun upload(path: String, bytes: ByteArray) = Unit
    override suspend fun download(path: String): ByteArray = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xd9.toByte())
    override suspend fun delete(path: String) = Unit
}
