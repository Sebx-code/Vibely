package com.sebxcode.vibely.server.controller

import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import java.util.concurrent.CompletionException
import java.util.concurrent.ExecutionException
import kotlin.test.*
import com.sebxcode.vibely.server.config.configureSerialization
import com.sebxcode.vibely.server.config.configureStatusPages

class TransactionErrorTest {
    @Test fun wrappedValidationErrorsKeepClientStatus()=testApplication {
        application {
            configureSerialization();configureStatusPages()
            routing {
                get("/invalid") {throw ExecutionException(CompletionException(IllegalArgumentException("Message ID already used")))}
                get("/conflict") {throw ExecutionException(IllegalStateException("Maximum 6 photos"))}
                get("/forbidden") {throw ExecutionException(SecurityException("Not your conversation"))}
            }
        }
        assertEquals(HttpStatusCode.BadRequest,client.get("/invalid").status)
        assertEquals(HttpStatusCode.Conflict,client.get("/conflict").status)
        assertEquals(HttpStatusCode.Forbidden,client.get("/forbidden").status)
    }
}
