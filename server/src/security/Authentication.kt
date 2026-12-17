package com.sebxcode.vibely.server.security

import io.ktor.server.application.*
import io.ktor.server.routing.RoutingContext
import io.ktor.util.AttributeKey
import com.sebxcode.vibely.server.exception.UnauthorizedException
import com.sebxcode.vibely.server.service.AuthService

internal val authKey = AttributeKey<AuthService>("vibely-auth")

internal suspend fun RoutingContext.authenticateFirebase(deletion: Boolean = false): String {
    val header = call.request.headers["Authorization"].orEmpty()
    if (!header.startsWith("Bearer ") || header.length !in 8..16384) throw UnauthorizedException()
    return call.application.attributes[authKey].authenticate(header.substring(7), deletion)
}
