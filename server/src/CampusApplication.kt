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

internal fun startCampus() {
    fun required(key: String) = requireNotNull(System.getenv(key)) { "Variable manquante : $key" }
    val gateway = LocalSupabase(required("SUPABASE_URL"),required("SUPABASE_PUBLISHABLE_KEY"),required("SUPABASE_SECRET_KEY"))
    val db = CampusDatabase(System.getenv("VIBELY_DB_URL") ?: "jdbc:postgresql://127.0.0.1:54322/postgres",
        System.getenv("VIBELY_DB_USER") ?: "postgres",required("VIBELY_DB_PASSWORD"))
    try {
        val push = ActivityPush.configured()
        embeddedServer(Netty,port = System.getenv("VIBELY_PORT")?.toInt() ?: 8082, host="127.0.0.1") {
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
        get("/health") { call.respondText("Vibely") }
        get("/api/mobile-config") { call.respond(mapOf("publishableKey" to gateway.publishableKey)) }
        campusRoutes(CampusService(db,gateway,push),gateway)
    }
}
