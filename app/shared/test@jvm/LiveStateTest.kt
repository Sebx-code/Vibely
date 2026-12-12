package org.example.tinder
import io.ktor.client.*
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.example.tinder.api.*
import org.example.tinder.data.*
import org.example.tinder.live.*
import kotlin.test.*

class LiveStateTest {
    private val auth="""{"localId":"me","idToken":"t","refreshToken":"r","expiresIn":"3600"}"""
    private val headers=headersOf(HttpHeaders.ContentType,"application/json")
    @Test fun signOutClearsSessionAndReturnsToDiscoveryOnNextLogin() = runBlocking {
        val api = TinderApi(ConnectionConfig("http://localhost:8082", "key"), HttpClient(MockEngine {
            respond(auth, headers = headers)
        }))
        try {
            api.signIn("a@example.test", "password")
            val state = LiveState(api, this)
            state.authenticated = true
            state.destination = org.example.tinder.ui.Destination.Messages
            state.drafts["previous"] = "Message privé"
            state.error = "Ancienne erreur"
            state.signOut()
            assertNull(api.session)
            assertFalse(state.authenticated)
            assertTrue(state.drafts.isEmpty())
            assertNull(state.error)
            assertEquals(org.example.tinder.ui.Destination.Feed, state.destination)
        } finally { api.close() }
    }
    @Test fun discoveryFailureDoesNotPreventConversationLoad()=runBlocking {
        val paths=mutableListOf<String>()
        val profile=UserProfileResponse("me","M","1990-01-01","Homme","",null,null,emptyList(),18,99,50,true,false)
        val api=TinderApi(ConnectionConfig("http://localhost:8082","key"),HttpClient(MockEngine {request ->
            paths+=request.url.encodedPath
            when(request.url.encodedPath) {
                "/v1/accounts:signInWithPassword" -> respond(auth,headers=headers)
                "/api/student-verification" -> respond("""{"status":"APPROVED"}""", headers=headers)
                "/api/feed" -> respond("[]",headers=headers)
                "/api/users/me" -> respond(Json.encodeToString(profile),headers=headers)
                "/api/discovery" -> respond("{}",HttpStatusCode.ServiceUnavailable,headers)
                "/api/conversations" -> respond("[]",headers=headers)
                else -> error("Unexpected request: ${request.url.encodedPath}")
            }
        }))
        try {
            api.signIn("a@example.test","password")
            val state=LiveState(api,this);state.loadAccount()
            assertTrue("/api/conversations" in paths)
            assertFalse("/api/subscriptions/me" in paths)
            assertTrue(state.discoveryUnavailable)
            assertTrue(state.error.orEmpty().contains("Découverte"))
        } finally {api.close()}
    }
    @Test fun readReceiptsOnlyForVisibleIncomingMessagesAndDeduplicated()=runBlocking {
        val paths=mutableListOf<String>()
        val api=TinderApi(ConnectionConfig("http://localhost:8082","key"),HttpClient(MockEngine {request ->
            if(request.url.host=="identitytoolkit.googleapis.com") respond(auth,headers=headers)
            else {paths+=request.url.encodedPath;respond("{}",headers=headers)}
        }))
        try {
            api.signIn("a@example.test","password")
            val state=LiveState(api,this)
            state.messages["c"]=listOf(
                MessageResponse("incoming","c","other","TEXT","Hi","now",null),
                MessageResponse("outgoing","c","me","TEXT","Hi","now",null),
                MessageResponse("hidden","c","other","TEXT","Hi","now",null))
            repeat(2) {state.markVisibleRead("c",setOf("incoming","outgoing"))}
            assertEquals(listOf("/api/conversations/c/messages/incoming/read"),paths)
        } finally {api.close()}
    }
}
