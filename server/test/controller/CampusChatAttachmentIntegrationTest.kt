package com.sebxcode.vibely.server.controller

import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.testApplication
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.sql.DriverManager
import java.util.UUID
import javax.imageio.ImageIO
import kotlin.test.*
import kotlinx.serialization.json.Json
import com.sebxcode.vibely.api.MessageResponse
import com.sebxcode.vibely.api.VOICE_SAMPLE_RATE
import com.sebxcode.vibely.api.VoiceWav
import com.sebxcode.vibely.server.campusModule
import com.sebxcode.vibely.server.integration.supabase.CampusGateway
import com.sebxcode.vibely.server.repository.CampusDatabase
import org.junit.jupiter.api.Assumptions.assumeTrue

class CampusChatAttachmentIntegrationTest {
    @Test fun attachmentsAreIdempotentAndRequireAnActiveConversationForEveryRead() {
        val url = System.getenv("VIBELY_TEST_DB_URL")
        val password = System.getenv("VIBELY_TEST_DB_PASSWORD")
        assumeTrue(!url.isNullOrBlank() && !password.isNullOrBlank(), "Run tests/vibely/ktor.sh")
        val sender = UUID.randomUUID()
        val recipient = UUID.randomUUID()
        val outsider = UUID.randomUUID()
        val chat = UUID.randomUUID()
        val anotherChat = UUID.randomUUID()
        val accounts = listOf(sender, recipient, outsider).joinToString(",") { "'$it'" }
        fun sql(statement: String) {
            DriverManager.getConnection(url, "postgres", password).use { db ->
                db.createStatement().use { it.executeUpdate(statement) }
            }
        }
        sql("insert into auth.users(id) select unnest(array[$accounts]::uuid[])")
        val db = CampusDatabase(requireNotNull(url), "postgres", requireNotNull(password))
        try {
            sql("insert into private.profiles(id,name,birth_date) select id,'Contact','2000-01-01' from auth.users where id in ($accounts)")
            sql("""insert into private.verifications(user_id,status,kind,expires_at)
                select id,'VERIFIED','AGE',now()+interval '1 year' from private.profiles where id in ($accounts)""")
            sql("""insert into private.connections(id,sender,recipient,accepted_at)
                values('$chat','$sender','$recipient',now()),('$anotherChat','$sender','$outsider',now())""")

            testApplication {
                application { campusModule(db, ChatTestGateway()) }
                val root = "/api/conversations/$chat/messages"
                val photo = png(Color.RED)
                suspend fun upload(actor: UUID, payload: ByteArray, key: String = "image-1") =
                    client.post("$root/attachments/image") {
                        bearerAuth(actor.toString())
                        header("X-Client-Message-Id", key)
                        contentType(ContentType.Image.PNG)
                        setBody(payload)
                    }
                assertEquals(HttpStatusCode.Forbidden, upload(outsider, photo).status)
                assertEquals(HttpStatusCode.BadRequest, upload(sender, byteArrayOf(1, 2, 3)).status)
                assertEquals(HttpStatusCode.PayloadTooLarge, upload(sender, ByteArray(5 * 1024 * 1024 + 1)).status)
                val response = upload(sender, photo)
                assertEquals(HttpStatusCode.Created, response.status)
                val message = Json.decodeFromString<MessageResponse>(response.bodyAsText())
                assertEquals("IMAGE", message.messageType)
                assertEquals(message.id, Json.decodeFromString<MessageResponse>(upload(sender, photo).bodyAsText()).id)
                assertEquals(HttpStatusCode.Conflict, upload(sender, png(Color.BLUE)).status)

                val listing = client.get(root) { bearerAuth(recipient.toString()) }
                assertEquals(listOf(message), Json.decodeFromString<List<MessageResponse>>(listing.bodyAsText()))
                val route = "$root/${message.id}/attachment"
                val read = client.get(route) { bearerAuth(recipient.toString()) }
                assertEquals(HttpStatusCode.OK, read.status)
                assertEquals("private, no-store", read.headers[HttpHeaders.CacheControl])
                assertEquals(ContentType.Image.JPEG, read.contentType())
                assertEquals(4, ImageIO.read(read.body<ByteArray>().inputStream()).width)
                assertEquals(HttpStatusCode.Unauthorized, client.get(route).status)
                assertEquals(HttpStatusCode.Forbidden, client.get(route) { bearerAuth(outsider.toString()) }.status)
                assertEquals(HttpStatusCode.NotFound, client.get("/api/conversations/$anotherChat/messages/${message.id}/attachment") {
                    bearerAuth(sender.toString())
                }.status)
                val wav = VoiceWav.encode(ByteArray(VOICE_SAMPLE_RATE * 2))
                suspend fun voiceUpload(payload: ByteArray, key: String) = client.post("$root/attachments/audio") {
                    bearerAuth(sender.toString())
                    header("X-Client-Message-Id", key)
                    contentType(ContentType.parse("audio/wav"))
                    setBody(payload)
                }
                assertEquals(HttpStatusCode.BadRequest, voiceUpload(photo, "audio-1").status)
                assertEquals(HttpStatusCode.Conflict, voiceUpload(wav, "image-1").status)
                val sentVoice = voiceUpload(wav, "audio-1")
                assertEquals(HttpStatusCode.Created, sentVoice.status)
                val voice = Json.decodeFromString<MessageResponse>(sentVoice.bodyAsText())
                assertEquals("AUDIO", voice.messageType)
                assertEquals(1000, voice.audioDurationMillis)
                assertEquals(voice.id, Json.decodeFromString<MessageResponse>(voiceUpload(wav, "audio-1").bodyAsText()).id)
                val voiceRoute = "$root/${voice.id}/attachment"
                val audio = client.get(voiceRoute) { bearerAuth(recipient.toString()) }
                assertEquals(HttpStatusCode.OK, audio.status)
                assertEquals(ContentType.parse("audio/wav"), audio.contentType())
                assertContentEquals(wav, audio.body<ByteArray>())

                sql("insert into private.blocked_users(owner_id,target) values('$recipient','$sender')")
                assertEquals(HttpStatusCode.Forbidden, client.get(route) { bearerAuth(sender.toString()) }.status)
                assertEquals(HttpStatusCode.Forbidden, client.get(route) { bearerAuth(recipient.toString()) }.status)
                assertEquals(HttpStatusCode.Forbidden, client.get(voiceRoute) { bearerAuth(recipient.toString()) }.status)
            }
        } finally {
            db.close()
            sql("delete from auth.users where id in ($accounts)")
        }
    }

    private fun png(color: Color): ByteArray = ByteArrayOutputStream().use { out ->
        val image = BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB)
        image.setRGB(0, 0, color.rgb)
        ImageIO.write(image, "png", out)
        out.toByteArray()
    }
}

private class ChatTestGateway : CampusGateway {
    override val publishableKey = "test-publishable"
    override suspend fun identify(jwt: String): UUID = UUID.fromString(jwt)
    override suspend fun deleteAccount(uid: UUID): Unit = error("Unexpected account deletion")
    override suspend fun upload(path: String, bytes: ByteArray): Unit = error("Unexpected storage write")
    override suspend fun download(path: String): ByteArray = error("Unexpected storage read")
    override suspend fun delete(path: String): Unit = error("Unexpected storage deletion")
}
