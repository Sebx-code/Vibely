package com.sebxcode.vibely

import io.ktor.client.*
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import kotlin.test.*
import com.sebxcode.vibely.api.ActivityNotice
import com.sebxcode.vibely.data.*
import com.sebxcode.vibely.live.*

class ActivityInboxTest {
    private val first = ActivityNotice("1", "MESSAGE", "chat", "Luc", 100)
    private val second = ActivityNotice("2", "COMMENT", "post", "Léa", 200)

    private fun api(handler: MockRequestHandler): VibelyApi =
        VibelyApi(ConnectionConfig("http://127.0.0.1:8082", "test"), HttpClient(MockEngine(handler)))

    @Test fun baselineAndUpdatesDoNotReplayOrRevealNames() {
        val api = api { error("Unexpected request") }
        try {
            val inbox = ActivityInbox(api)
            assertNull(inbox.reconcile(listOf(first), null))
            assertEquals(1, inbox.unread)
            assertEquals(second, inbox.reconcile(listOf(second, second, first), null))
            assertEquals(2, inbox.unread)
            assertNull(inbox.reconcile(listOf(second, first), null))
            assertNull(inbox.reconcile(listOf(first.copy(id = "older")), null))
            assertNull(inbox.reconcile(listOf(first.copy(id = "3", createdAt = 300)), "chat"))
            assertNull(inbox.reconcile(listOf(first.copy(id = "3")), null))
            inbox.opened = true
            assertNull(inbox.reconcile(listOf(second.copy(id = "4")), null))
            inbox.clear()
            assertFalse(inbox.opened)
            assertEquals(0, inbox.unread)
            assertNull(inbox.reconcile(listOf(first), null))
            for (type in listOf("MESSAGE", "COMMENT", "REACTION", "FRIEND", "CIRCLE")) {
                for (english in listOf(true, false)) {
                    val title = alertTitle(type, english)
                    assertTrue(title.length in 1..40)
                    assertFalse(title.contains(first.actorName))
                }
            }
        } finally { api.close() }
    }

    private val auth = """{"localId":"reader","idToken":"session","refreshToken":"refresh","expiresIn":"3600"}"""
    private val headers = headersOf(HttpHeaders.ContentType, "application/json")

    @Test fun readIsConfirmedByServerAndDoesNotAffectOtherRows() = runBlocking<Unit> {
        var fail = true
        var calls = 0
        val api = api { req ->
            if (req.url.host == "identitytoolkit.googleapis.com") respond(auth, headers = headers)
            else {
                assertEquals("Bearer session", req.headers[HttpHeaders.Authorization])
                assertEquals("/api/notifications/read", req.url.encodedPath)
                assertEquals(HttpMethod.Put, req.method)
                val body = Json.parseToJsonElement(req.body.toByteArray().decodeToString()).jsonObject
                assertEquals(listOf("1"), body.getValue("ids").jsonArray.map { it.jsonPrimitive.content })
                calls++
                if (fail) respond("{}", HttpStatusCode.ServiceUnavailable)
                else respond("", HttpStatusCode.NoContent)
            }
        }
        try {
            api.signIn("reader@example.test", "mock")
            val inbox = ActivityInbox(api)
            inbox.reconcile(listOf(first, second), null)
            assertFailsWith<ApiFailure> { inbox.markRead(listOf(first)) }
            assertEquals(2, inbox.unread)
            fail = false
            inbox.markRead(listOf(first, first))
            assertEquals(listOf(true, false), inbox.items.map { it.read })
            inbox.markRead(inbox.items.take(1))
            assertEquals(2, calls)
            assertFailsWith<IllegalArgumentException> { api.readNotices(emptyList()) }
            assertFailsWith<IllegalArgumentException> { api.readNotices(listOf("a", "a")) }
            assertFailsWith<IllegalArgumentException> { api.readNotices(List(51) { it.toString() }) }
        } finally { api.close() }
    }

    @Test fun withdrawnAccessRemovesNamesAndDoesNotTriggerAlerts() = runBlocking {
        val api = api { req ->
            if (req.url.host == "identitytoolkit.googleapis.com") respond(auth, headers = headers)
            else respond("{}", HttpStatusCode.Forbidden)
        }
        try {
            api.signIn("reader@example.test", "mock")
            val inbox = ActivityInbox(api)
            inbox.reconcile(listOf(first), null)
            assertNull(inbox.refresh { null })
            assertTrue(inbox.items.isEmpty())
            assertTrue(inbox.unavailable)
            assertFalse(inbox.loading)
            assertTrue(inbox.accessDenied)
            inbox.clear()
            assertFalse(inbox.accessDenied)
        } finally { api.close() }
    }

    @Test fun latePollCannotRestoreActivityAfterSignOut() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val proceed = CompletableDeferred<Unit>()
        val api = api { req ->
            if (req.url.host == "identitytoolkit.googleapis.com") respond(auth, headers = headers)
            else {
                assertEquals("/api/notifications", req.url.encodedPath)
                started.complete(Unit)
                proceed.await()
                respond(Json.encodeToString(listOf(first)), headers = headers)
            }
        }
        try {
            api.signIn("reader@example.test", "mock")
            val state = LiveState(api, this)
            val attempt = async { state.inbox.refresh { null } }
            withTimeout(5000) { started.await() }
            state.signOut()
            proceed.complete(Unit)
            assertNull(attempt.await())
            assertTrue(state.inbox.items.isEmpty())
            assertFalse(state.inbox.loading)
        } finally { api.close() }
    }
}
