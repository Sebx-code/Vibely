package org.example.tinder.server

import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.*
import org.example.tinder.server.config.*
import org.example.tinder.server.controller.campusRoutes
import org.example.tinder.server.integration.supabase.*
import org.example.tinder.server.repository.CampusDatabase
import org.example.tinder.server.service.CampusService

internal fun startCampus() {
    fun required(key: String) = requireNotNull(System.getenv(key)) { "Variable manquante : $key" }
    val gateway = LocalSupabase(required("SUPABASE_URL"),required("SUPABASE_PUBLISHABLE_KEY"),required("SUPABASE_SECRET_KEY"))
    val db = CampusDatabase(System.getenv("VIBELY_DB_URL") ?: "jdbc:postgresql://127.0.0.1:54322/postgres",
        System.getenv("VIBELY_DB_USER") ?: "postgres",required("VIBELY_DB_PASSWORD"))
    try {
        embeddedServer(Netty,port = System.getenv("TINDER_PORT")?.toInt() ?: 8082, host="127.0.0.1") {
            campusModule(db,gateway)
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

internal fun Application.campusModule(db: CampusDatabase,gateway: CampusGateway) {
    configureSerialization()
    configureStatusPages()
    configureRequestLimits()
    routing {
        get("/health") { call.respondText("Vibely") }
        get("/api/mobile-config") { call.respond(mapOf("publishableKey" to gateway.publishableKey)) }
        campusRoutes(CampusService(db,gateway),gateway)
    }
}
