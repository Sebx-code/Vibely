package com.sebxcode.vibely

import com.sebxcode.vibely.data.*
import kotlin.test.*

class BetaOriginTest {
    @Test fun acceptsOnlyTheCompiledApiAndVibelyAuth() {
        val api = "https://api.example.test"
        assertEquals(BETA_AUTH,authEndpoint(api,api,BETA_AUTH))
        for (other in listOf(null,"http://localhost:54321","$BETA_AUTH.example.org")) {
            assertFailsWith<IllegalArgumentException> { authEndpoint(api,api,other) }
        }
        assertFailsWith<IllegalArgumentException> { authEndpoint("$api.example.org",api,BETA_AUTH) }
        assertFailsWith<IllegalArgumentException> { authEndpoint("http://api.example.test",api,null) }
        assertEquals("http://127.0.0.1:54321",authEndpoint("http://127.0.0.1:8082",api,null))
        assertFailsWith<IllegalArgumentException> { authEndpoint("http://127.0.0.1:8082",api,BETA_AUTH) }
    }
}
