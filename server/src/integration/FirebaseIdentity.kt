package com.sebxcode.vibely.server.integration

import com.google.firebase.auth.FirebaseAuthException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.config.FirebaseService
import com.sebxcode.vibely.server.exception.UnauthorizedException

fun interface IdentityVerifier {
    suspend fun verify(token: String, checkRevoked: Boolean): String
}

class FirebaseIdentity : IdentityVerifier {
    override suspend fun verify(token: String, checkRevoked: Boolean): String = withContext(Dispatchers.IO) {
        try {
            FirebaseService.auth.verifyIdToken(token, checkRevoked).uid
        } catch (_: FirebaseAuthException) {
            throw UnauthorizedException()
        } catch (_: IllegalArgumentException) {
            throw UnauthorizedException()
        }
    }
    suspend fun delete(uid: String): Unit = withContext(Dispatchers.IO) {
        try { FirebaseService.auth.deleteUser(uid) }
        catch (e: FirebaseAuthException) {
            if (e.authErrorCode != com.google.firebase.auth.AuthErrorCode.USER_NOT_FOUND) throw e
        }
    }
}
