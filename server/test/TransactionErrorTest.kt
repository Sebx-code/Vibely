package com.sebxcode.vibely.server
import io.ktor.server.testing.*
import io.ktor.server.routing.*
import io.ktor.client.request.*
import io.ktor.http.*
import com.sebxcode.vibely.server.plugins.*
import java.util.concurrent.ExecutionException
import java.util.concurrent.CompletionException
import kotlin.test.*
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
