package com.sebxcode.vibely

import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import kotlin.test.*
import com.sebxcode.vibely.live.*

class PushRegistrationTest {
    private class Device : DeviceAlerts() {
        override val pushPlatform = "android"
        var token = "first"
        var allowed = true
        var calls = 0
        override suspend fun pushToken(): String { calls++; return token }
        override fun enabled(uid: String) = allowed
        override fun enable(uid: String, result: (Boolean) -> Unit) = result(allowed)
        override fun disable(uid: String) { allowed = false }
        override fun display(title: String, body: String) = Unit
        override fun clear() = Unit
    }

    private val vault = TestVault()
    private val device = Device()
    private val requests = mutableListOf<String>()
    private var offline = false
    private val api = SessionFixtures.api(vault) { req ->
        if (req.url.encodedPath == "/auth/v1/token") {
            respond(SessionFixtures.session("test"), headers = SessionFixtures.headers)
        } else {
            assertEquals("/api/push", req.url.encodedPath)
            assertEquals(HttpMethod.Post, req.method)
            assertTrue(req.headers[HttpHeaders.Authorization]!!.startsWith("Bearer "))
            val body = Json.parseToJsonElement(req.body.toByteArray().decodeToString()).jsonObject
            assertEquals(setOf("platform", "token", "enabled"), body.keys)
            assertEquals("android", body.getValue("platform").jsonPrimitive.content)
            requests.add(body.getValue("token").jsonPrimitive.content + "/" + body["enabled"])
            respond("", if (offline) HttpStatusCode.ServiceUnavailable else HttpStatusCode.NoContent)
        }
    }

    @Test fun localConsentDoesNotEnablePushAndRotationRevokesOldToken() = runBlocking {
        try {
            api.signIn("member@example.test", "mock")
            val push = PushRegistration(api)
            push.sync("member", device)
            assertEquals(0, device.calls)
            push.consent("member", true)
            push.sync("member", device)
            assertFalse(push.failed)
            device.token = "second"
            val restored = PushRegistration(api)
            restored.sync("member", device)
            device.allowed = false
            restored.sync("member", device)
            assertFalse(restored.requested)
            assertEquals(listOf("first/true","first/false","second/true","second/false"), requests)
        } finally { api.close() }
    }

    @Test fun offlineLogoutRetriesRevocationWithoutOptingBackIn() = runBlocking {
        try {
            api.signIn("member@example.test", "mock")
            val push = PushRegistration(api)
            push.consent("member", true)
            push.sync("member", device)
            offline = true
            coroutineScope {
                api.onSignOut = { push.signOut(this) }
                api.signOut()
            }
            offline = false
            api.signIn("member@example.test", "mock")
            val restored = PushRegistration(api)
            restored.sync("member", device)
            restored.sync("member", device)
            assertFalse(restored.requested)
            assertEquals(listOf("first/true","first/false","first/false"), requests)
            assertFalse(vault.values.containsValue("first"))
        } finally { api.close() }
    }

    @Test fun registrationFailureAndAccountChangeDoNotTransferConsent() = runBlocking {
        try {
            api.signIn("member@example.test", "mock")
            val push = PushRegistration(api)
            push.consent("member", true)
            offline = true
            push.sync("member", device)
            assertTrue(push.failed)
            offline = false
            push.sync("member", device)
            assertFalse(push.failed)
            vault.write("vibely.push.owner", "other")
            push.sync("member", device)
            assertFalse(push.requested)
            assertEquals(listOf("first/true","first/true","first/false"), requests)
        } finally { api.close() }
    }
}
