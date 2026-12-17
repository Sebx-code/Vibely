package com.sebxcode.vibely
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import com.sebxcode.vibely.data.*
import com.sebxcode.vibely.live.*
import com.sebxcode.vibely.api.*
import kotlin.test.*
import org.junit.jupiter.api.Assumptions.assumeTrue

class LiveClientE2ETest {
    @Test fun twoAccountsThroughRealClientAndLiveState()=runBlocking {
        assumeTrue(System.getenv("VIBELY_E2E")=="1","Requires local demo emulators and fixture runner")
        val fixture=Json.parseToJsonElement(Files.readString(Path.of("/tmp/vibely-e2e-accounts.json"))).jsonArray
        val port = System.getenv("VIBELY_PORT")?.toInt() ?: 8082
        val config=ConnectionConfig("http://127.0.0.1:$port","demo-key","http://127.0.0.1:9099")
        val a=VibelyApi(config);val b=VibelyApi(config)
        try {
            val sa=LiveState(a,this);val sb=LiveState(b,this)
            for((index,state) in listOf(sa,sb).withIndex()) {
                val data=fixture[index].jsonObject
                state.login(data.getValue("email").jsonPrimitive.content,data.getValue("password").jsonPrimitive.content,false)
                withTimeout(20000) {while(state.busy) delay(20)}
                assertTrue(state.authenticated)
                assertFalse(state.needsProfile)
            }
            assertNull(sa.error);assertNull(sb.error)
            a.session!!.expiresAt=0
            assertEquals(fixture[0].jsonObject.getValue("uid").jsonPrimitive.content,a.me().uid)
            assertTrue(a.session!!.expiresAt>0)
            assertEquals(1,sa.conversations.size);assertEquals(1,sb.conversations.size)
            val id=sa.conversations.single().id
            sb.open(sb.conversations.single())
            withTimeout(20000) {while(sb.busy) delay(20)}
            assertNull(sb.error)
            sb.drafts[id]="Message depuis le client Kotlin B"
            sb.send(id)
            withTimeout(20000) {while(sb.busy) delay(20)}
            assertNull(sb.error);assertEquals("",sb.drafts[id]);assertFalse(sb.failed.containsKey(id))
            sa.open(sa.conversations.single())
            withTimeout(20000) {while(sa.busy) delay(20)}
            assertNull(sa.error)
            val incoming=sa.messages.getValue(id).first {it.content=="Message depuis le client Kotlin B"}
            sa.markVisibleRead(id,setOf(incoming.id))
            sb.poll()
            assertNotNull(sb.messages.getValue(id).first {it.id==incoming.id}.readAt)
            sa.profileDraft=ProfileDraft(sa.me).apply {bio="Brouillon gardé"}
            sa.destination=com.sebxcode.vibely.ui.Destination.Messages
            sa.destination=com.sebxcode.vibely.ui.Destination.Profile
            assertEquals("Brouillon gardé",sa.profileDraft?.bio)
            val old=sa.me!!.bio
            a.updateProfile(UpdateUserRequest(bio="Profil modifié depuis le client"))
            assertEquals("Profil modifié depuis le client",a.me().bio)
            a.updateProfile(UpdateUserRequest(bio=old))
            val photo=b.me().photos.first()
            val image = assertNotNull(javax.imageio.ImageIO.read(a.fetchPhotoBytes(photo.storagePath).inputStream()))
            assertEquals(2, image.width)
            assertEquals(2, image.height)
            sa.signOut();sb.signOut()
            assertNull(sa.profileDraft);assertTrue(sa.messages.isEmpty())
        } finally {a.close();b.close()}
    }
}
