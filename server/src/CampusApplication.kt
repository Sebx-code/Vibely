package com.sebxcode.vibely.server

import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.*
import com.sebxcode.vibely.server.config.*
import com.sebxcode.vibely.server.controller.campusRoutes
import com.sebxcode.vibely.server.integration.supabase.*
import com.sebxcode.vibely.server.repository.CampusDatabase
import com.sebxcode.vibely.server.service.ActivityPush
import com.sebxcode.vibely.server.service.CampusService
import java.nio.file.Path
import java.util.UUID

internal enum class CampusDeployment(val host: String) {
    LOCAL("127.0.0.1"),
    RENDER("0.0.0.0");

    fun port(env: (String) -> String?): Int {
        val name = if (this == RENDER) "PORT" else "VIBELY_PORT"
        val value = env(name) ?: if (this == LOCAL) "8082" else throw IllegalArgumentException("Variable manquante : $name")
        return requireNotNull(value.toIntOrNull()?.takeIf { it in 1..65535 }) { "Port invalide : $name" }
    }

    companion object {
        fun fromEnvironment(env: (String) -> String?): CampusDeployment = when (env("VIBELY_DEPLOYMENT")) {
            null, "local" -> LOCAL
            "render" -> RENDER
            else -> throw IllegalArgumentException("VIBELY_DEPLOYMENT invalide")
        }
    }
}

internal fun startCampus() {
    val env: (String) -> String? = System::getenv
    fun required(key: String) = requireNotNull(env(key)?.takeUnless(String::isBlank)) { "Variable manquante : $key" }
    val deployment = CampusDeployment.fromEnvironment(env)
    val port = deployment.port(env)
    val gateway = LocalSupabase(
        required("SUPABASE_URL"),
        required("SUPABASE_PUBLISHABLE_KEY"),
        required("SUPABASE_SECRET_KEY"),
        cloud = deployment == CampusDeployment.RENDER,
    )
    val projectRef = gateway.projectRef
    val db = if (projectRef == null) {
        CampusDatabase(
            env("VIBELY_DB_URL") ?: "jdbc:postgresql://127.0.0.1:54322/postgres",
            env("VIBELY_DB_USER") ?: "postgres",
            required("VIBELY_DB_PASSWORD"),
        )
    } else {
        CampusDatabase.forSupabase(
            required("VIBELY_DB_URL"),
            required("VIBELY_DB_USER"),
            required("VIBELY_DB_PASSWORD"),
            projectRef,
            Path.of(required("VIBELY_DB_ROOT_CERT")),
        )
    }
    try {
        if (projectRef != null) {
            runBlocking { db.tx(UUID(0, 0)) { value("select id from private.profiles where false") } }
        }
        val push = ActivityPush.configured()
        embeddedServer(Netty, port = port, host = deployment.host) {
            campusModule(db,gateway,push)
            launch {
                while (isActive) {
                    try { push.deliver(db,log) } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { log.warn("Traitement des notifications à distance interrompu.") }
                    delay(3000)
                }
            }
            val maintenance = CampusService(db,gateway)
            launch {
                while(isActive) {
                    try { maintenance.clean() } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { log.warn("Nettoyage différé.") }
                    delay(60000)
                }
            }
        }.start(wait=true)
    } finally { db.close() }
}

internal fun Application.campusModule(db: CampusDatabase,gateway: CampusGateway,push: ActivityPush = ActivityPush.disabled()) {
    configureSerialization()
    configureStatusPages()
    configureRequestLimits()
    routing {
        campusBootstrapRoutes(gateway)
        campusRoutes(CampusService(db,gateway,push),gateway)
    }
}

internal fun Route.campusBootstrapRoutes(gateway: CampusGateway) {
    get("/health") { call.respondText("Vibely") }
    get("/api/mobile-config") {
        call.respond(buildMap {
            put("publishableKey", gateway.publishableKey)
            gateway.supabaseUrl?.let { put("supabaseUrl", it) }
        })
    }
}
