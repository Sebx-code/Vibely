package com.sebxcode.vibely.server.plugins

import com.sebxcode.vibely.server.config.FirebaseService
import com.sebxcode.vibely.server.service.StudentCommunityService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Firebase Authentication middleware.
 * Extracts the Firebase ID token from the Authorization header,
 * verifies it, and stores the UID in the call attributes.
 */
val FirebaseUserKey = io.ktor.util.AttributeKey<String>("firebaseUid")

suspend fun RoutingContext.authenticateFirebase(deletion: Boolean = false): String? {
    val authHeader = call.request.headers["Authorization"]
    if (authHeader == null || !authHeader.startsWith("Bearer ")) {
        call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Missing or invalid Authorization header"))
        return null
    }

    val token = authHeader.removePrefix("Bearer ")
    return try {
        val decodedToken = withContext(Dispatchers.IO) {
            FirebaseService.auth.verifyIdToken(token, !deletion)
        }
        val uid = decodedToken.uid
        if(!deletion) {
            val deleting=withContext(Dispatchers.IO) {FirebaseService.firestore.collection("account_deletions").document(uid).get().get().exists()}
            if(deleting) {
                call.respond(HttpStatusCode.Conflict,mapOf("error" to "account_deleting", "message" to "Suppression du compte en cours. Réessayez la suppression pour la terminer."))
                return null
            }
        }
        call.attributes.put(FirebaseUserKey, uid)
        uid
    } catch (e: Exception) {
        call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Invalid or expired Firebase token"))
        null
    }
}

/** Convenience: get authenticated UID from call attributes */
fun ApplicationCall.firebaseUid(): String = attributes[FirebaseUserKey]

/** Only the server-side review record grants access to the community. */
suspend fun RoutingContext.authenticateStudent(): String? {
    val uid = authenticateFirebase() ?: return null
    if (!StudentCommunityService().approved(uid)) {
        call.respond(HttpStatusCode.Forbidden, com.sebxcode.vibely.api.ApiError("student_verification_required", "Vérifiez votre statut étudiant."))
        return null
    }
    return uid
}
