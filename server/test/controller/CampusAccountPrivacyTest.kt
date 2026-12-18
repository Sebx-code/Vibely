package com.sebxcode.vibely.server.controller

import com.sebxcode.vibely.server.campusModule
import com.sebxcode.vibely.server.exception.UnauthorizedException
import com.sebxcode.vibely.server.integration.supabase.CampusGateway
import com.sebxcode.vibely.server.repository.CampusDatabase
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlinx.serialization.json.*
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.sql.DriverManager
import java.util.UUID
import kotlin.test.*

class CampusAccountPrivacyTest {
    @Test
    fun exportIsPrivateAndDeletionPreservesTheRemainingCircle() {
        val url = System.getenv("VIBELY_TEST_DB_URL")
        val password = System.getenv("VIBELY_TEST_DB_PASSWORD")
        assumeTrue(!url.isNullOrBlank() && !password.isNullOrBlank(), "Run tests/vibely/ktor.sh")
        val owner = UUID.randomUUID()
        val other = UUID.randomUUID()
        val circle = UUID.randomUUID()
        val lonelyCircle = UUID.randomUUID()
        val conversation = UUID.randomUUID()
        val ownPost = UUID.randomUUID()
        val otherPost = UUID.randomUUID()
        val ownProof = "age-verifications/$owner/${UUID.randomUUID()}.jpg"
        val ownPhoto = "avatars/$owner/${UUID.randomUUID()}.jpg"
        val ownVideo = "post-media/$owner/${UUID.randomUUID()}.mp4"
        val ownAlbumPhoto = "post-media/$owner/${UUID.randomUUID()}.jpg"
        val otherImage = "post-media/$other/${UUID.randomUUID()}.jpg"
        val token = "not-for-export"
        fun write(command: String) = DriverManager.getConnection(url,"postgres",password).use { db ->
            db.createStatement().use { it.executeUpdate(command) }
        }
        fun strings(query: String) = DriverManager.getConnection(url,"postgres",password).use { db ->
            db.createStatement().use { sql ->
                sql.executeQuery(query).use { rows -> buildList { while (rows.next()) add(rows.getString(1)) } }
            }
        }

        val gateway = object : CampusGateway {
            override val publishableKey = "test"
            override suspend fun identify(jwt: String): UUID {
                val account = UUID.fromString(jwt)
                if (strings("select id from auth.users where id='$account'").isEmpty()) throw UnauthorizedException()
                return account
            }
            override suspend fun deleteAccount(uid: UUID) { write("delete from auth.users where id='$uid'") }
            override suspend fun upload(path: String, bytes: ByteArray) = error("Unexpected upload")
            override suspend fun download(path: String): ByteArray = error("Unexpected download")
            override suspend fun delete(path: String) = error("Unexpected Storage delete")
        }
        try {
            write("""
                insert into auth.users(id,email) values('$owner','owner-private@example.test'),('$other','other-private@example.test');
                insert into private.profiles(id,name,birth_date,bio) values
                  ('$owner','Alice','2001-01-02','my-private-biography'),('$other','Bob','2000-02-01','another-profile-biography');
                insert into private.verifications(user_id,kind,proof_path) values('$owner','AGE','$ownProof');
                insert into private.photos(id,user_id,path,position,primary_photo)
                  values(gen_random_uuid(),'$owner','$ownPhoto',0,true);
                insert into private.activity_push_devices(platform,token,user_id) values('android','$token','$owner');
                insert into private.circles(id,name) values('$circle','Cercle partagé'),('$lonelyCircle','Cercle sans membre');
                insert into private.circle_members(circle_id,user_id,role) values
                  ('$circle','$owner','OWNER'),('$circle','$other','ADMIN'),('$lonelyCircle','$owner','OWNER');
                insert into public.posts(id,author_id,circle_id,body,media_path) values
                  ('$ownPost','$owner','$lonelyCircle','my-own-post','$ownVideo'),
                  ('$otherPost','$other','$circle','another-author-post','$otherImage');
                insert into private.post_photos(post_id,position,path) values('$ownPost',2,'$ownAlbumPhoto');
                insert into private.connections(id,sender,recipient,accepted_at) values('$conversation','$owner','$other',now());
                insert into public.messages(conversation_id,sender_id,content,client_id) values
                  ('$conversation','$owner','my-own-message','unique-owner'),
                  ('$conversation','$other','another-author-message','unique-other');
                insert into private.audit_logs(actor,action,subject) values('$other','SUSPEND','$owner');
            """.trimIndent())
            CampusDatabase(requireNotNull(url),"postgres",requireNotNull(password)).use { db ->
                testApplication {
                    application { campusModule(db,gateway) }
                    val path = "/api/users/me/export"
                    assertEquals(HttpStatusCode.Unauthorized,client.get(path).status)

                    val response = client.get("$path?userId=$other") { bearerAuth(owner.toString()) }
                    assertEquals(HttpStatusCode.OK,response.status)
                    assertEquals("private, no-store",response.headers[HttpHeaders.CacheControl])
                    val body = response.bodyAsText()
                    val document = Json.parseToJsonElement(body).jsonObject
                    assertEquals(owner.toString(),document.getValue("account").jsonObject.getValue("id").jsonPrimitive.content)
                    assertEquals(1,document.getValue("schema_version").jsonPrimitive.int)
                    assertEquals(1,document.getValue("profile_photos").jsonArray.size)
                    assertEquals(1,document.getValue("album_photos").jsonArray.size)
                    for (value in listOf("owner-private@example.test","my-private-biography","2001-01-02","my-own-message","my-own-post"))
                        assertContains(body,value)
                    for (value in listOf("other-private@example.test","another-profile-biography","another-author-message",
                        "another-author-post",ownProof,ownPhoto,ownVideo,ownAlbumPhoto,token,"unique-owner"))
                        assertFalse(body.contains(value),"Private data must be excluded")

                    val otherExport = client.get(path) { bearerAuth(other.toString()) }
                    assertEquals(HttpStatusCode.OK,otherExport.status)
                    assertFalse(otherExport.bodyAsText().contains("my-own-message"))

                    assertEquals(HttpStatusCode.NoContent,client.delete("/api/users/me") { bearerAuth(owner.toString()) }.status)
                    assertEquals(HttpStatusCode.Unauthorized,client.get(path) { bearerAuth(owner.toString()) }.status)
                }
            }
            assertTrue(strings("select id from private.profiles where id='$owner'").isEmpty())
            assertTrue(strings("select id from private.circles where id='$lonelyCircle'").isEmpty())
            assertEquals(listOf(other.toString()),strings("select user_id from private.circle_members where circle_id='$circle' and role='OWNER'"))
            assertEquals(listOf(otherPost.toString()),strings("select id from public.posts where circle_id='$circle'"))
            assertTrue(strings("select id from public.messages where conversation_id='$conversation'").isEmpty())
            assertTrue(strings("select id from private.audit_logs where subject='$owner'").isEmpty())
            assertEquals(setOf(ownProof,ownPhoto,ownVideo,ownAlbumPhoto),
                strings("select path from private.purge_queue where path like '%/$owner/%'").toSet())
        } finally {
            write("""
                delete from private.audit_logs where actor='$other';
                delete from auth.users where id in ('$owner','$other');
                delete from private.purge_queue where path like '%/$owner/%' or path like '%/$other/%';
            """.trimIndent())
        }
    }
}
