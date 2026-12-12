package org.example.tinder.server.controller

import io.ktor.server.routing.RoutingContext
import org.example.tinder.server.request.documentId

internal fun RoutingContext.pathId(name: String): String = documentId(call.parameters[name])
