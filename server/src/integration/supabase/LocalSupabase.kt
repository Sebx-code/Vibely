package com.sebxcode.vibely.server.integration.supabase

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import com.sebxcode.vibely.server.exception.*

interface CampusGateway {
    val publishableKey: String
    val supabaseUrl: String? get() = null
    suspend fun deleteAccount(uid: UUID)
    suspend fun identify(jwt: String): UUID
    suspend fun upload(path: String, bytes: ByteArray)
    suspend fun download(path: String): ByteArray
    suspend fun delete(path: String)
}

internal class LocalSupabase(
    origin: String,
    override val publishableKey: String,
    private val storageKey: String,
    cloud: Boolean = false,
) : CampusGateway {
    private val origin = origin.removeSuffix("/")
    val projectRef = if (cloud) {
        val match = Regex("https://([a-z0-9]{20})[.]supabase[.]co").matchEntire(this.origin)
        requireNotNull(match) { "SUPABASE_URL doit indiquer l’origine HTTPS du projet Supabase." }.groupValues[1]
    } else {
        null
    }
    override val supabaseUrl = this.origin.takeIf { cloud }

    init {
        if (cloud) {
            require(storageKey.startsWith("sb_secret_")) { "SUPABASE_SECRET_KEY doit contenir une clé secrète Supabase." }
        } else {
            require(origin in setOf("http://127.0.0.1:54321","http://localhost:54321"))
        }
        require(publishableKey.isNotBlank() && storageKey.isNotBlank() && publishableKey != storageKey)
        require(publishableKey.startsWith("sb_publishable_") ||
            (!cloud && runCatching { payload(publishableKey)["role"]?.jsonPrimitive?.content == "anon" }.getOrDefault(false)))
    }
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build()
    private fun payload(jwt: String): JsonObject {
        val parts = jwt.split('.')
        require(parts.size == 3 && parts.all { it.isNotEmpty() })
        return Json.parseToJsonElement(Base64.getUrlDecoder().decode(parts[1]).decodeToString()).jsonObject
    }

    private suspend fun send(builder: HttpRequest.Builder): HttpResponse<ByteArray> = withContext(Dispatchers.IO) {
        try {
            http.send(builder.timeout(Duration.ofSeconds(12)).build(), HttpResponse.BodyHandlers.ofByteArray())
        } catch (_: java.io.IOException) { throw ExternalServiceException("Service Supabase indisponible.") }
    }

    // Auth checks the signature using the project's actual signing configuration.
    override suspend fun identify(jwt: String): UUID {
        val uid = try {
            require(jwt.length in 32..8192)
            val claims = payload(jwt)
            require(claims["iss"]?.jsonPrimitive?.content == "$origin/auth/v1")
            require(claims["aud"]?.jsonPrimitive?.content == "authenticated")
            require(claims["role"]?.jsonPrimitive?.content == "authenticated")
            require(claims.getValue("exp").jsonPrimitive.long > Instant.now().epochSecond)
            UUID.fromString(claims.getValue("sub").jsonPrimitive.content)
        } catch (_: Exception) { throw UnauthorizedException() }
        val response = send(HttpRequest.newBuilder(URI("$origin/auth/v1/user"))
            .header("apikey",publishableKey).header("Authorization","Bearer $jwt"))
        if (response.statusCode() >= 500) throw ExternalServiceException("Authentification indisponible.")
        if (response.statusCode() != 200) throw UnauthorizedException()
        val user = Json.parseToJsonElement(response.body().decodeToString()).jsonObject
        if (user["id"]?.jsonPrimitive?.content != uid.toString() ||
            user["email_confirmed_at"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()) throw UnauthorizedException()
        return uid
    }

    override suspend fun deleteAccount(uid: UUID) {
        val admin = HttpRequest.newBuilder(URI("$origin/auth/v1/admin/users/$uid")).header("apikey",storageKey)
        if (!storageKey.startsWith("sb_secret_")) admin.header("Authorization","Bearer $storageKey")
        send(admin.DELETE()).checked()
    }

    private fun storage(path: String): HttpRequest.Builder {
        require(path.matches(Regex("post-media/[0-9a-f-]{36}/[0-9a-f-]{36}[.]mp4")) ||
            path.matches(Regex("(age-verifications|student-verifications|post-media|avatars)/[0-9a-f-]{36}/[0-9a-f-]{36}\\.jpg")))
        return HttpRequest.newBuilder(URI("$origin/storage/v1/object/$path")).header("apikey",storageKey)
            .apply { if (!storageKey.startsWith("sb_secret_")) header("Authorization","Bearer $storageKey") }
    }
    private fun HttpResponse<ByteArray>.checked(): ByteArray {
        if (statusCode() !in 200..299) throw ExternalServiceException("Stockage indisponible.")
        return body()
    }
    override suspend fun upload(path: String, bytes: ByteArray) {
        send(storage(path).header("Content-Type",if (path.endsWith(".mp4")) "video/mp4" else "image/jpeg").POST(HttpRequest.BodyPublishers.ofByteArray(bytes))).checked()
    }
    override suspend fun download(path: String) = send(storage(path)).checked()
    override suspend fun delete(path: String) {
        val response = send(storage(path).DELETE())
        if (response.statusCode() != 404) response.checked()
    }
}
