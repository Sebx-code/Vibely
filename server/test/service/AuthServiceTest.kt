package org.example.tinder.server.service

import kotlin.test.*
import kotlinx.coroutines.runBlocking
import org.example.tinder.server.exception.ConflictException
import org.example.tinder.server.exception.UnauthorizedException
import org.example.tinder.server.integration.IdentityVerifier

class AuthServiceTest {
    @Test fun verifiedPrincipalOwnsTheRequest() = runBlocking {
        val checks = mutableListOf<Boolean>()
        val auth = AuthService(IdentityVerifier { token, revoke ->
            if (token != "test-token") throw UnauthorizedException()
            checks += revoke
            "verified-user"
        }) { uid -> uid == "verified-user" }
        assertFailsWith<UnauthorizedException> { auth.authenticate("bad",false) }
        assertFailsWith<ConflictException> { auth.authenticate("test-token",false) }
        assertEquals("verified-user", auth.authenticate("test-token",true))
        assertEquals(listOf(true,false), checks)
    }
}
