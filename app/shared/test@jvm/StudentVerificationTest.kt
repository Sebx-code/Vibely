package org.example.tinder

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.*
import org.example.tinder.api.*
import org.example.tinder.data.*
import org.example.tinder.live.LiveState
import org.example.tinder.ui.Destination

class StudentVerificationTest {
    @Test fun reviewUnlocksFeedInTheSameMobileSession() = runBlocking {
        var status = StudentStatus.UNVERIFIED
        var fetchedFeed = 0
        val profile = UserProfileResponse("me","Anna","2000-01-01","Femme","",null,null,emptyList(),18,99,50,true,false)
        val http = HttpClient(MockEngine { req ->
            val json = when (req.url.encodedPath) {
                "/v1/accounts:signInWithPassword" -> """{"localId":"me","idToken":"student","refreshToken":"refresh","expiresIn":"3600"}"""
                "/api/users/me" -> Json.encodeToString(profile)
                "/api/student-verification" -> {
                    assertEquals("Bearer student", req.headers[HttpHeaders.Authorization])
                    if (req.method == HttpMethod.Post) status = StudentStatus.PENDING
                    Json.encodeToString(VerificationState(status))
                }
                "/api/feed" -> {
                    assertEquals(StudentStatus.APPROVED, status)
                    fetchedFeed++
                    Json.encodeToString(listOf(CommunityPost("one", "Anna", "Bonjour !", 1)))
                }
                "/api/discovery" -> Json.encodeToString(DiscoveryResponse(emptyList()))
                "/api/conversations" -> "[]"
                else -> error("Requête inattendue")
            }
            respond(json, headers = headersOf(HttpHeaders.ContentType, "application/json"))
        })
        val api = TinderApi(ConnectionConfig("http://localhost:8082","key"), http)
        try {
            api.signIn("student@example.test", "password")
            val state = LiveState(api, this)
            state.loadAccount()
            assertEquals(StudentStatus.UNVERIFIED, state.verification?.status)
            state.verification = api.submitProof(PickedPhoto(byteArrayOf(1), "image/png", "carte.png"))
            state.loadAccount()
            assertEquals(StudentStatus.PENDING, state.verification?.status)
            assertEquals(0, fetchedFeed)
            status = StudentStatus.APPROVED
            state.loadAccount()
            assertEquals(Destination.Feed, state.destination)
            assertEquals("Bonjour !", state.feed.single().text)
            assertEquals(1, fetchedFeed)
            state.signOut()
            assertNull(state.verification)
            assertTrue(state.feed.isEmpty())
        } finally { api.close() }
    }
}
