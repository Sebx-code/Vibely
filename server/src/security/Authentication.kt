package org.example.tinder.server.security

import io.ktor.server.application.*
import io.ktor.server.routing.RoutingContext
import io.ktor.util.AttributeKey
import org.example.tinder.server.exception.UnauthorizedException
import org.example.tinder.server.service.AuthService

internal val authKey = AttributeKey<AuthService>("tinder-auth")

internal suspend fun RoutingContext.authenticateFirebase(deletion: Boolean = false): String {
    val header = call.request.headers["Authorization"].orEmpty()
    if (!header.startsWith("Bearer ") || header.length !in 8..16384) throw UnauthorizedException()
    return call.application.attributes[authKey].authenticate(header.substring(7), deletion)
}
