package com.sebxcode.vibely.server.service

import kotlin.test.*
import kotlinx.coroutines.runBlocking
import com.sebxcode.vibely.server.exception.ConflictException
import com.sebxcode.vibely.server.exception.UnauthorizedException
import com.sebxcode.vibely.server.integration.IdentityVerifier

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
