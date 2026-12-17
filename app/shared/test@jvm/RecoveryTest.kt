package com.sebxcode.vibely

import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.Json
import kotlin.test.*
import com.sebxcode.vibely.SessionFixtures.headers
import com.sebxcode.vibely.api.*
import com.sebxcode.vibely.data.*
import com.sebxcode.vibely.live.*

class RecoveryTest {
    private val vault = TestVault().apply { write(SESSION_KEY,"previous") }
    private var online = true
    private var deny = false
    private var feedDown = false
    private var suspendFeed: CompletableDeferred<Unit>? = null
    private val sent = mutableListOf<SendMessageRequest>()
    private val profile = UserProfileResponse("member","Test","2000-01-01",null,null,null,null,
        emptyList(),18,35,100,true,true)

    private fun client() = SessionFixtures.api(vault) { req ->
        when (val path = req.url.encodedPath) {
            "/health" -> if (online) respond("Vibely") else respond("",HttpStatusCode.ServiceUnavailable)
            "/auth/v1/token" -> if (online) respond(SessionFixtures.session("rotated"),headers=headers)
                else respond("{}",HttpStatusCode.ServiceUnavailable,headers)
            "/api/users/me" -> respond(Json.encodeToString(profile),headers=headers)
            "/api/age-verification" -> respond("""{"status":"APPROVED"}""",headers=headers)
            "/api/feed" -> {
                suspendFeed?.let {
                    it.complete(Unit)
                    awaitCancellation()
                }
                if (feedDown) respond("{}",HttpStatusCode.ServiceUnavailable) else respond("[]")
            }
            "/api/discovery" -> respond("""{"profiles":[]}""")
            "/api/conversations" -> respond("[]")
            "/api/conversations/chat/messages" -> {
                sent.add(Json.decodeFromString<SendMessageRequest>(req.body.toByteArray().decodeToString()))
                if (!online) throw kotlinx.io.IOException("lost acknowledgement")
                if (deny) respond("{}",HttpStatusCode.Forbidden)
                else respond(Json.encodeToString(MessageResponse("server-id","chat","member","TEXT","hello","2026-12-15")))
            }
            else -> error("Unexpected path $path")
        }
    }

    private suspend fun LiveState.awaitAction() = withTimeout(5000) { while (busy) yield() }

    @Test fun restartAfterLostResponseReusesMessageKeyAndClearsQueue() = runBlocking {
        val first = client()
        try {
            val state = LiveState(first,this)
            state.restore()
            assertTrue(state.canParticipate,state.error)
            online = false
            state.drafts["chat"] = "hello"
            state.send("chat")
            state.awaitAction()
            assertNotNull(vault.read(OUTBOX_KEY))
            state.resumeWhenOnline()
            assertEquals(1,sent.size)
        } finally { first.close() }
        val second = client()
        try {
            val state = LiveState(second,this)
            state.restore()
            assertTrue(state.restorePending)
            online = true
            state.resumeWhenOnline()
            assertTrue(state.authenticated,state.error)
            assertEquals(sent.single(),state.failed["chat"])
            state.resumeWhenOnline()
            state.resumeWhenOnline()
            assertEquals(2,sent.size)
            assertNotNull(sent.first().clientMessageId)
            assertEquals(sent.first(),sent.last())
            assertEquals("server-id",state.messages.getValue("chat").single().id)
            assertNull(vault.read(OUTBOX_KEY))
            assertFalse(state.recoveryNeeded)
        } finally { second.close() }
    }

    @Test fun partialLoadRetriesButDeniedMessageStaysEditable() = runBlocking {
        val api = client()
        try {
            val state = LiveState(api,this)
            feedDown = true
            state.restore()
            assertTrue(state.recoveryNeeded)
            feedDown = false
            state.resumeWhenOnline()
            assertFalse(state.recoveryNeeded)
            assertNull(state.error)
            deny = true
            state.drafts["chat"] = "hello"
            state.send("chat")
            state.awaitAction()
            state.resumeWhenOnline()
            assertEquals(1,sent.size)
            assertFalse(state.recoveryNeeded)
            assertEquals("hello",state.drafts["chat"])
            assertNull(vault.read(OUTBOX_KEY))
        } finally { api.close() }
    }

    @Test fun interruptedForegroundReloadResumesOnReturn() = runBlocking {
        val api = client()
        try {
            val state = LiveState(api,this)
            feedDown = true
            state.restore()
            feedDown = false
            val started = CompletableDeferred<Unit>()
            suspendFeed = started
            val loading = launch { state.resumeWhenOnline() }
            withTimeout(5000) { started.await() }
            loading.cancelAndJoin()
            assertFalse(state.busy)
            assertTrue(state.recoveryNeeded)
            suspendFeed = null
            state.resumeWhenOnline()
            assertFalse(state.recoveryNeeded)
            assertNull(state.error)
        } finally { api.close() }
    }

    @Test fun stopRetryAndLogoutClearQueuedMessages() = runBlocking {
        val api = client()
        try {
            val state = LiveState(api,this)
            state.restore()
            online = false
            state.drafts["chat"] = "hello"
            state.send("chat")
            state.awaitAction()
            state.cancelPending("chat")
            state.awaitAction()
            assertFalse(state.recoveryNeeded)
            assertNull(vault.read(OUTBOX_KEY))
            state.send("chat")
            state.awaitAction()
            assertNotNull(vault.read(OUTBOX_KEY))
            state.signOut()
            online = true
            state.resumeWhenOnline()
            assertTrue(vault.values.isEmpty())
            assertTrue(state.failed.isEmpty())
            assertEquals(2,sent.size)
        } finally { api.close() }
    }

    @Test fun anotherAccountCannotReadOrResendPendingText() {
        val outbox = MessageOutbox(vault)
        outbox.enqueue("member","chat",SendMessageRequest("private","original"))
        assertFailsWith<IllegalArgumentException> {
            outbox.enqueue("member","chat",SendMessageRequest("duplicate","next"))
        }
        val next = MessageOutbox(vault)
        next.bind("other")
        assertTrue(next.items.isEmpty())
        assertNull(vault.read(OUTBOX_KEY))
    }
}
