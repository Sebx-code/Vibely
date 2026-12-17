package com.sebxcode.vibely.server.service

import com.google.auth.oauth2.ServiceAccountCredentials
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyFactory
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import com.sebxcode.vibely.server.repository.*
import org.slf4j.Logger

@Serializable
internal data class PushRegistration(val platform: String, val token: String, val enabled: Boolean)

internal enum class PushResult { SENT, INVALID, FAILED }

internal class ActivityPush(private val providers: Map<String, (String) -> PushResult>) {
    fun supports(platform: String) = platform in providers

    suspend fun deliver(db: CampusDatabase, log: Logger) {
        if (providers.isEmpty()) return
        val system = UUID(0,0)
        db.tx(system) { expirePush() }
        coroutineScope {
            providers.forEach { (platform, send) ->
                launch {
                    val targets = db.tx(system) { claimPush(platform) }
                    targets.chunked(4).forEach { batch ->
                        coroutineScope {
                            batch.forEach { target ->
                                launch {
                                    if (!db.tx(system) { stillEligibleForPush(target) }) return@launch
                                    val result = try {
                                        withContext(Dispatchers.IO) { send(target.token) }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        PushResult.FAILED
                                    }
                                    when (result) {
                                        PushResult.INVALID -> db.tx(system) { invalidatePush(target) }
                                        PushResult.FAILED -> log.warn("Livraison push différée ou refusée par le fournisseur {}.",platform)
                                        PushResult.SENT -> Unit
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    companion object {
        fun disabled() = ActivityPush(emptyMap())

        fun configured(env: (String) -> String? = System::getenv): ActivityPush {
            val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()
            return ActivityPush(buildMap {
                val googleFile = env("VIBELY_FCM_CREDENTIALS_FILE")
                val googleProject = env("VIBELY_FCM_PROJECT_ID")
                if (!googleFile.isNullOrBlank() && !googleProject.isNullOrBlank()) {
                    require(googleProject.matches(Regex("[a-z0-9-]+")))
                    val credentials = Files.newInputStream(Path.of(googleFile)).use {
                        ServiceAccountCredentials.fromStream(it).createScoped(listOf("https://www.googleapis.com/auth/firebase.messaging"))
                    }
                    val fcm = FcmPush(client,googleProject) {
                        credentials.refreshIfExpired()
                        checkNotNull(credentials.accessToken).tokenValue
                    }
                    put("android",fcm::send)
                }
                val keyFile = env("VIBELY_APNS_KEY_FILE")
                val keyId = env("VIBELY_APNS_KEY_ID")
                val teamId = env("VIBELY_APNS_TEAM_ID")
                val bundleId = env("VIBELY_APNS_BUNDLE_ID")
                if (!keyFile.isNullOrBlank() && !keyId.isNullOrBlank() && !teamId.isNullOrBlank() && !bundleId.isNullOrBlank()) {
                    val pem = Files.readString(Path.of(keyFile))
                        .replace("-----BEGIN PRIVATE KEY-----","")
                        .replace("-----END PRIVATE KEY-----","")
                        .filterNot(Char::isWhitespace)
                    val key = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem)))
                    val apns = ApnsPush(client,bundleId,env("VIBELY_APNS_PRODUCTION") == "true",ApnsJwt(teamId,keyId,key))
                    put("ios",apns::send)
                }
            })
        }
    }
}

private const val PUSH_TITLE = "Vibely"
private const val PUSH_BODY = "Tu as une nouvelle activité."

private fun pushAlert() = buildJsonObject {
    put("title",PUSH_TITLE)
    put("body",PUSH_BODY)
}

private fun HttpClient.post(uri: String, token: String, data: JsonObject, headers: Map<String,String> = emptyMap()): HttpResponse<String> {
    val request = HttpRequest.newBuilder(URI.create(uri))
        .timeout(Duration.ofSeconds(8))
        .header("Content-Type","application/json")
        .header("Authorization","Bearer $token")
    headers.forEach { (name,value) -> request.header(name,value) }
    return send(request.POST(HttpRequest.BodyPublishers.ofString(data.toString())).build(),HttpResponse.BodyHandlers.ofString())
}

private class FcmPush(private val client: HttpClient, private val project: String, private val bearer: () -> String) {
    fun send(device: String): PushResult {
        val response = client.post("https://fcm.googleapis.com/v1/projects/$project/messages:send",bearer(),buildJsonObject {
            putJsonObject("message") {
                put("token",device)
                put("notification",pushAlert())
                putJsonObject("android") {
                    put("ttl","0s")
                    put("priority","HIGH")
                    put("collapse_key","vibely.activity")
                    putJsonObject("notification") {
                        put("channel_id","vibely_activity")
                        put("click_action","com.sebxcode.vibely.OPEN_INBOX")
                        put("tag","vibely.activity")
                        put("visibility","SECRET")
                    }
                }
            }
        })
        return when {
            response.statusCode() in 200..299 -> PushResult.SENT
            response.statusCode() == 404 && fcmUnregistered(response.body()) -> PushResult.INVALID
            else -> PushResult.FAILED
        }
    }

    private fun fcmUnregistered(body: String): Boolean {
        val details = Json.parseToJsonElement(body).jsonObject["error"]?.jsonObject?.get("details")?.jsonArray.orEmpty()
        return details.any {
            it.jsonObject["errorCode"]?.jsonPrimitive?.content == "UNREGISTERED"
        }
    }
}

private class ApnsPush(
    private val client: HttpClient,
    private val bundleId: String,
    production: Boolean,
    private val jwt: ApnsJwt,
) {
    private val host = if (production) "api.push.apple.com" else "api.sandbox.push.apple.com"

    fun send(device: String): PushResult {
        val response = client.post("https://$host/3/device/$device",jwt.current(),buildJsonObject {
            putJsonObject("aps") { put("alert",pushAlert()) }
        },mapOf(
            "apns-topic" to bundleId,
            "apns-push-type" to "alert",
            "apns-expiration" to "0",
            "apns-collapse-id" to "vibely.activity",
        ))
        return when (response.statusCode()) {
            200 -> PushResult.SENT
            410 -> PushResult.INVALID
            else -> PushResult.FAILED
        }
    }
}

internal class ApnsJwt(private val teamId: String, private val keyId: String, private val key: PrivateKey) {
    private var cached: String? = null
    private var signedAt = 0L

    @Synchronized
    fun current(): String {
        val now = Instant.now().epochSecond
        cached?.let { if (now-signedAt in 0 until 2700) return it }
        val encoder = Base64.getUrlEncoder().withoutPadding()
        val header = buildJsonObject { put("alg","ES256"); put("kid",keyId) }
        val claims = buildJsonObject { put("iss",teamId); put("iat",now) }
        val unsigned = "${encoder.encodeToString(header.toString().toByteArray())}.${encoder.encodeToString(claims.toString().toByteArray())}"
        val signer = Signature.getInstance("SHA256withECDSAinP1363Format")
        signer.initSign(key)
        signer.update(unsigned.toByteArray())
        val result = "$unsigned.${encoder.encodeToString(signer.sign())}"
        signedAt = now
        cached = result
        return result
    }
}
