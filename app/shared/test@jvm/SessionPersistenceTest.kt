package com.sebxcode.vibely

import com.sebxcode.vibely.SessionFixtures.api
import com.sebxcode.vibely.SessionFixtures.headers
import com.sebxcode.vibely.SessionFixtures.session
import io.ktor.client.*
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.*
import kotlin.test.*
import com.sebxcode.vibely.data.*
import com.sebxcode.vibely.live.*

internal class TestVault : DeviceVault {
    val values = mutableMapOf<String,String>()
    override fun read(key: String) = values[key]
    override fun write(key: String, value: String?) {
        if (value == null) values.remove(key) else values[key] = value
    }
}

internal object SessionFixtures {
    val headers = headersOf(HttpHeaders.ContentType,"application/json")
    fun api(vault: DeviceVault, handler: MockRequestHandler): VibelyApi {
        val engine = MockEngine { req ->
            when (req.url.encodedPath) {
                "/api/mobile-config" -> respond("""{"publishableKey":"local-public-key"}""",headers=headers)
                "/auth/v1/logout" -> respond("",HttpStatusCode.NoContent)
                else -> handler(req)
            }
        }
        return VibelyApi(ConnectionConfig("http://127.0.0.1:8082","",useVibely=true),HttpClient(engine) { install(io.ktor.client.plugins.HttpTimeout) },vault)
    }
    // Realtime decodes the expiry even with a mock HTTP engine. No real signature or account.
    private fun encode(text: String) = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray())
    private val fakeToken = listOf(encode("""{"alg":"HS256","typ":"JWT"}"""),
        encode("""{"exp":4102444800,"sub":"member"}"""),encode("fixture")).joinToString(".")
    fun session(token: String) = """{"access_token":"$fakeToken","refresh_token":"$token","token_type":"bearer",
        "expires_in":3600,"user":{"aud":"authenticated","id":"member"}}"""

}

class SessionPersistenceTest {
    @Test fun onlyRefreshTokenSurvivesProcessCloseAndRotatesOnRestore() = runBlocking {
        val vault = TestVault()
        val first = api(vault) { req ->
            assertEquals("password",req.url.parameters["grant_type"])
            respond(session("initial"),headers=headers)
        }
        try { first.signIn("member@example.test","fake-test-only") } finally { first.close() }
        assertEquals(mapOf(SESSION_KEY to "initial"),vault.values)
        var calls = 0
        val second = api(vault) { req ->
            assertEquals("refresh_token",req.url.parameters["grant_type"])
            calls++
            respond(session("rotated"),headers=headers)
        }
        try {
            awaitAll(async { second.restoreSession() },async { second.restoreSession() })
            assertEquals(1,calls)
            assertEquals("member",second.session?.uid)
            assertEquals(mapOf(SESSION_KEY to "rotated"),vault.values)
            second.signOut()
            assertTrue(vault.values.isEmpty())
            assertFalse(second.restoreSession())
        } finally { second.close() }
    }

    @Test fun transientFailureKeepsSessionButInvalidRefreshClearsIt() = runBlocking {
        val vault = TestVault().apply { write(SESSION_KEY,"previous") }
        var unavailable = true
        val api = api(vault) {
            if (unavailable) respond("{}",HttpStatusCode.ServiceUnavailable,headers)
            else respond("""{"error_code":"refresh_token_not_found","msg":"invalid refresh"}""",HttpStatusCode.BadRequest,headers)
        }
        try {
            val state = LiveState(api,this)
            state.restore()
            assertTrue(state.restorePending)
            assertFalse(state.authenticated)
            assertEquals("previous",vault.read(SESSION_KEY))
            unavailable = false
            state.restore()
            assertFalse(state.restorePending)
            assertFalse(state.authenticated)
            assertNull(vault.read(SESSION_KEY))
        } finally { api.close() }
    }

    @Test fun lateRefreshCannotReopenSignedOutAccount() = runBlocking {
        val vault = TestVault().apply { write(SESSION_KEY,"old") }
        val started = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val api = api(vault) {
            started.complete(Unit)
            resume.await()
            respond(session("late"),headers=headers)
        }
        try {
            val request = async { runCatching { api.restoreSession() } }
            withTimeout(5000) { started.await() }
            api.signOut()
            resume.complete(Unit)
            assertTrue(request.await().isFailure)
            assertNull(api.session)
            assertTrue(vault.values.isEmpty())
        } finally { api.close() }
    }
}
