package org.example.tinder.server.service

import org.example.tinder.server.exception.ConflictException
import org.example.tinder.server.integration.IdentityVerifier

class AuthService(private val identity: IdentityVerifier, private val deleting: suspend (String) -> Boolean) {
    suspend fun authenticate(token: String, deletion: Boolean): String {
        val uid = identity.verify(token, !deletion)
        if (!deletion && deleting(uid)) throw ConflictException("Suppression du compte en cours.", "account_deleting")
        return uid
    }
}
