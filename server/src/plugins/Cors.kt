package com.sebxcode.vibely.server.plugins

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.plugins.cors.routing.*

fun Application.configureCors() {
    install(CORS) {
        val origins = System.getenv("CORS_ORIGINS")?.split(',')?.map { it.trim() }
            ?: listOf("http://localhost:8081", "http://127.0.0.1:8081", "http://localhost:8080", "http://127.0.0.1:8080")
        origins.filter { it.isNotBlank() }.forEach { origin ->
            val url = Url(origin)
            require(url.protocol.name in listOf("http", "https")) { "Invalid CORS origin" }
            allowHost(url.hostWithPort, schemes = listOf(url.protocol.name))
        }
        allowHeader(HttpHeaders.Authorization)
        allowHeader(HttpHeaders.ContentType)
        allowMethod(HttpMethod.Get)
        allowMethod(HttpMethod.Post)
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Delete)
        allowMethod(HttpMethod.Options)
    }
}
