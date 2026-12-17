package com.sebxcode.vibely.server.controller

import io.ktor.server.routing.RoutingContext
import com.sebxcode.vibely.server.request.documentId

internal fun RoutingContext.pathId(name: String): String = documentId(call.parameters[name])
