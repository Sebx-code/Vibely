package com.sebxcode.vibely

import io.ktor.client.*
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import com.sebxcode.vibely.api.*
import com.sebxcode.vibely.data.*
import com.sebxcode.vibely.live.CircleAction
import com.sebxcode.vibely.live.circleActions
import kotlin.test.*

class VibelyApiTest {
    private val auth="""{"localId":"user-a","idToken":"token-1","refreshToken":"refresh-1","expiresIn":"3600"}"""
    private fun jsonHeaders()=headersOf(HttpHeaders.ContentType,"application/json")
    @Test fun circleActionsRespectRoleAndIdentity() {
        val member = CircleMember("member","MEMBER","Membre")
        val owner = CircleMember("owner","OWNER","Propriétaire")
        val admin = CircleMember("admin","ADMIN","Admin")
        assertTrue(circleActions("OWNER",owner,"owner").isEmpty())
        assertTrue(circleActions("MEMBER",admin,"member").isEmpty())
        assertTrue(circleActions("ADMIN",owner,"admin").isEmpty())
        assertTrue(circleActions("ADMIN",admin,"second-admin").isEmpty())
        assertEquals(listOf(CircleAction.REMOVE),circleActions("ADMIN",member,"admin"))
        assertEquals(listOf(CircleAction.CANCEL),circleActions("OWNER",member.copy(role="INVITED"),"owner"))
        assertEquals(listOf(CircleAction.REMOVE),circleActions("OWNER",member.copy(displayName=null),"owner"))
        assertEquals(listOf(CircleAction.DEMOTE,CircleAction.TRANSFER,CircleAction.REMOVE),circleActions("OWNER",admin,"owner"))
        assertContains(circleActions("OWNER",member,"owner"),CircleAction.PROMOTE)
    }

    @Test fun circleMembershipRequestsUseDistinctAuthenticatedRoutes() = runBlocking {
        val calls = mutableListOf<String>()
        val api = VibelyApi(ConnectionConfig("http://localhost:8082","public-key"),HttpClient(MockEngine { req ->
            if (req.url.host == "identitytoolkit.googleapis.com") respond(auth,headers=jsonHeaders())
            else {
                assertEquals("Bearer token-1",req.headers[HttpHeaders.Authorization])
                calls += req.method.value + " " + req.url.encodedPath
                if (req.method == HttpMethod.Get) respond("""[{"uid":"other","role":"MEMBER"}]""",headers=jsonHeaders())
                else respond("",HttpStatusCode.NoContent)
            }
        }))
        try {
            api.signIn("a@example.test","fake-password")
            assertNull(api.circleMembers("club").single().displayName)
            api.declineCircle("club")
            api.changeCircleRole("club","other","ADMIN")
            api.removeFromCircle("club","other",true)
            api.removeFromCircle("club","other",false)
            api.leaveCircle("club")
            assertEquals(listOf("GET /api/circles/club/members","POST /api/circles/club/decline",
                "PUT /api/circles/club/members/other/role","DELETE /api/circles/club/invitations/other",
                "DELETE /api/circles/club/members/other","DELETE /api/circles/club/membership"),calls)
        } finally { api.close() }
    }

    @Test fun campusSignupUsesSameTransportForKtorAndSupabase() = runBlocking {
        val requests = mutableListOf<String>()
        val http = HttpClient(MockEngine { request ->
            val url = request.url
            assertEquals("127.0.0.1", url.host)
            requests += "${url.port}${url.encodedPath}"
            when (url.port) {
                8082 -> respond("""{"publishableKey":"local-public-key"}""", headers = jsonHeaders())
                54321 -> {
                    assertEquals(HttpMethod.Post, request.method)
                    assertEquals("local-public-key", request.headers["apikey"])
                    respond("""{"code":400,"msg":"Invalid email"}""", HttpStatusCode.BadRequest, jsonHeaders())
                }
                else -> error("Unexpected port")
            }
        })
        val api = VibelyApi(ConnectionConfig("http://127.0.0.1:8082", "", useVibely = true), http)
        try {
            assertFailsWith<ApiFailure> { api.signIn("student@example.test", "fake-password", create = true) }
            assertEquals(listOf("8082/api/mobile-config", "54321/auth/v1/signup"), requests)
            assertNull(api.session)
        } finally { api.close() }
    }

    @Test fun signInAndDiscoveryUseSeparateAuthAndSharedContracts()= runBlocking {
        val requests=mutableListOf<String>()
        val engine=MockEngine {request->
            requests+=request.url.encodedPath
            when(request.url.host) {
                "identitytoolkit.googleapis.com" -> {
                    assertNull(request.headers[HttpHeaders.Authorization])
                    assertEquals("public-key",request.url.parameters["key"])
                    respond(auth,headers=jsonHeaders())
                }
                else -> {
                    assertEquals("Bearer token-1",request.headers[HttpHeaders.Authorization])
                    assertEquals("cursor-1",request.url.parameters["cursor"])
                    assertEquals("Café",request.url.parameters["interest"])
                    respond("""{"profiles":[{"user":{"uid":"b","displayName":"B","age":25,"gender":null,"bio":null},"distanceKm":3}],"nextCursor":"cursor-2"}""",headers=jsonHeaders())
                }
            }
        }
        val api=VibelyApi(ConnectionConfig("http://localhost:8082","public-key"),HttpClient(engine))
        try {
            api.signIn("a@example.test","fake-password")
            val page=api.discovery("cursor-1","Café")
            assertEquals("b",page.profiles.single().user.uid)
            assertEquals("cursor-2",page.nextCursor)
            assertEquals(listOf("/v1/accounts:signInWithPassword","/api/discovery"),requests)
        } finally {api.close()}
    }
    @Test fun unauthorizedRefreshesOnceAndRetriesWithNewToken()=runBlocking {
        var backendCalls=0;var refreshCalls=0
        val engine=MockEngine {request->when(request.url.host) {
            "identitytoolkit.googleapis.com" -> respond(auth,headers=jsonHeaders())
            "securetoken.googleapis.com" -> {
                refreshCalls++;assertNull(request.headers[HttpHeaders.Authorization])
                respond("""{"id_token":"token-2","refresh_token":"refresh-2","expires_in":"3600"}""",headers=jsonHeaders())
            }
            else -> {backendCalls++;if(backendCalls==1) respond("{}",HttpStatusCode.Unauthorized,headers=jsonHeaders()) else {
                assertEquals("Bearer token-2",request.headers[HttpHeaders.Authorization]);respond("[]",headers=jsonHeaders())
            }}
        }}
        val api=VibelyApi(ConnectionConfig("http://localhost:8082","public-key"),HttpClient(engine))
        try {api.signIn("a@example.test","fake-password");assertTrue(api.conversations().isEmpty());assertEquals(1,refreshCalls);assertEquals(2,backendCalls)} finally {api.close()}
    }
    @Test fun invalidCredentialsGiveAnActionableMessage() = runBlocking {
        val engine = MockEngine {
            respond("""{"error":{"message":"INVALID_LOGIN_CREDENTIALS"}}""", HttpStatusCode.BadRequest, headers=jsonHeaders())
        }
        val api = VibelyApi(ConnectionConfig("http://localhost:8082", "public-key"), HttpClient(engine))
        try {
            val error = assertFailsWith<ApiFailure> { api.signIn("a@example.test", "wrong-password") }
            assertEquals("L’adresse e-mail ou le mot de passe est incorrect.", error.message)
        } finally { api.close() }
    }
    @Test fun retriesKeepMessageIdAndServerErrorsAreVisible()=runBlocking {
        val bodies=mutableListOf<String>()
        val engine=MockEngine {request->if(request.url.host=="identitytoolkit.googleapis.com") respond(auth,headers=jsonHeaders()) else {
            bodies+=request.body.toByteArray().decodeToString()
            respond("""{"error":"unavailable","message":"Try again"}""",HttpStatusCode.ServiceUnavailable,headers=jsonHeaders())
        }}
        val api=VibelyApi(ConnectionConfig("http://localhost:8082","public-key"),HttpClient(engine))
        try {
            api.signIn("a@example.test","fake-password")
            val message=SendMessageRequest("Hello","stable-id")
            repeat(2) {
                val error=assertFailsWith<ApiFailure> {api.send("conversation-a",message)}
                assertEquals(503,error.status)
                assertEquals("Impossible d’envoyer le message pour le moment. Réessayez dans la conversation.", error.message)
                assertFalse(error.message.orEmpty().contains("Try again"))
            }
            assertEquals(bodies[0],bodies[1]);assertEquals("stable-id",Json.parseToJsonElement(bodies[0]).jsonObject["clientMessageId"]?.jsonPrimitive?.content)
        } finally {api.close()}
    }
    @Test fun citySearchDoesNotSendFirebaseCredentials()=runBlocking {
        val engine=MockEngine {request->
            if(request.url.host=="identitytoolkit.googleapis.com") respond(auth,headers=jsonHeaders()) else {
                assertEquals("geocoding-api.open-meteo.com",request.url.host)
                assertNull(request.headers[HttpHeaders.Authorization])
                assertNull(request.url.parameters["key"])
                assertEquals("Douala",request.url.parameters["name"])
                respond("""{"results":[{"name":"Douala","latitude":4.05,"longitude":9.7,"country":"Cameroun","admin1":"Littoral"}]}""",headers=jsonHeaders())
            }
        }
        val api=VibelyApi(ConnectionConfig("http://localhost:8082","public-key"),HttpClient(engine))
        try {
            api.signIn("a@example.test","fake-password")
            val city=api.searchCities(" Douala ").single()
            assertEquals("Douala, Littoral, Cameroun",city.label)
            assertEquals(4.05,city.latitude)
        } finally {api.close()}
    }
    @Test fun nonLocalPlaintextAndEmbeddedCredentialsAreRejected() {
        assertFailsWith<IllegalArgumentException> {ConnectionConfig("http://example.com","key").validate()}
        assertFailsWith<IllegalArgumentException> {ConnectionConfig("https://user:password@example.com","key").validate()}
        ConnectionConfig("http://10.0.2.2:8082","key").validate()
        ConnectionConfig("https://api.example.com","key").validate()
    }

    @Test fun uploadAndFetchPhotoUseBearerAndValidatePath(): Unit = runBlocking {
        val samplePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val engine = MockEngine { request ->
            when {
                request.url.host == "identitytoolkit.googleapis.com" -> respond(auth, headers = jsonHeaders())
                request.url.encodedPath == "/api/users/me/photos/upload" -> {
                    assertEquals("Bearer token-1", request.headers[HttpHeaders.Authorization])
                    assertEquals("1", request.url.parameters["displayOrder"])
                    assertEquals("true", request.url.parameters["isPrimary"])
                    assertEquals("image/png", request.body.contentType?.toString())
                    assertContentEquals(samplePng, request.body.toByteArray())
                    respond("""{"id":"p1","storagePath":"/api/photos/p1","displayOrder":1,"isPrimary":true}""", HttpStatusCode.Created, jsonHeaders())
                }
                request.url.encodedPath == "/api/users/me/photos/p1/primary" -> {
                    assertEquals(HttpMethod.Put, request.method)
                    assertEquals("Bearer token-1", request.headers[HttpHeaders.Authorization])
                    respond("""{"message":"Primary photo updated"}""", HttpStatusCode.OK, jsonHeaders())
                }
                request.url.encodedPath == "/api/photos/p1" -> {
                    assertEquals("Bearer token-1", request.headers[HttpHeaders.Authorization])
                    respond(samplePng, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/png"))
                }
                else -> error("Unexpected path ${request.url.encodedPath}")
            }
        }
        val api = VibelyApi(ConnectionConfig("http://localhost:8082", "public-key"), HttpClient(engine))
        try {
            api.signIn("a@example.test", "fake-password")
            val uploaded = api.uploadPhoto(samplePng, "image/png", 1, true)
            assertEquals("p1", uploaded.id)
            assertEquals("/api/photos/p1", uploaded.storagePath)
            assertTrue(uploaded.isPrimary)
            api.setPrimaryPhoto("p1")
            val fetched = api.fetchPhotoBytes("/api/photos/p1")
            assertContentEquals(samplePng, fetched)
            assertFailsWith<IllegalArgumentException> { api.fetchPhotoBytes("https://evil.example/img.png") }
        } finally {
            api.close()
        }
    }
}
