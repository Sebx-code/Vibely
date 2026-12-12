package org.example.tinder.server

import org.example.tinder.server.config.FirebaseService
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.http.*
import kotlinx.coroutines.*
import org.example.tinder.server.repositories.AccountDeletion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.example.tinder.server.plugins.configureCors
import org.example.tinder.server.plugins.configureSerialization
import org.example.tinder.server.plugins.configureStatusPages
import org.example.tinder.server.routes.*
import org.example.tinder.server.controller.studentCommunityRoutes

fun main() {
    val provider = System.getenv("VIBELY_BACKEND") ?: if (System.getenv("FIRESTORE_EMULATOR_HOST") != null) "firebase" else "supabase"
    if (provider == "supabase") return startCampus()
    require(provider=="firebase") { "VIBELY_BACKEND invalide" }
    FirebaseService.initialize()
    val maintenance=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    maintenance.launch {
        while(isActive) {
            try {AccountDeletion().resumePending()} catch(e: CancellationException) {throw e} catch(_: Exception) {
                System.err.println("Account deletion retry deferred; cleanup will retry in 60 seconds.")
            }
            delay(60000)
        }
    }
    Runtime.getRuntime().addShutdownHook(Thread {maintenance.cancel()})

    embeddedServer(
        Netty,
        port = System.getenv("TINDER_PORT")?.toInt() ?: 8082,
        host = "0.0.0.0",
        module = Application::module
    ).start(wait = true)
}

fun Application.module() {
    // Install plugins
    configureSerialization()
    configureCors()
    configureStatusPages()

    // Register routes
    routing {
        get("/") {
            call.respondText("Tinder API is running")
        }

        get("/health") {
            call.respondText("Server is healthy")
        }

        get("/health/firebase") {
            try {
                withContext(Dispatchers.IO) {
                    FirebaseService.firestore
                        .collection("users")
                        .limit(1)
                        .get()
                        .get()
                }

                call.respondText(
                    "Firebase Firestore connected successfully",
                    status = HttpStatusCode.OK
                )

            } catch (e: Exception) {
                e.printStackTrace()

                call.respondText(
                    "Firebase connection failed",
                    status = HttpStatusCode.ServiceUnavailable
                )
            }
        }

        // API Routes
        studentCommunityRoutes()
        helpRoutes()
        discoveryRoutes()
        userRoutes()
        swipeRoutes()
        matchRoutes()
        conversationRoutes()
        blockRoutes()
        reportRoutes()
        subscriptionRoutes()
    }
}
