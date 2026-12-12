package org.example.tinder.data

import io.ktor.client.*
import io.ktor.client.plugins.*
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.utils.io.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.readByteArray
import kotlinx.serialization.json.*
import org.example.tinder.api.*
import kotlin.time.Clock

expect fun platformApiUrl(): String
expect fun platformAuthEmulatorUrl(): String?

data class ConnectionConfig(val apiUrl: String, val firebaseApiKey: String, val authEmulatorUrl: String? = platformAuthEmulatorUrl()) {
    fun validate() {
        val url = Url(apiUrl)
        require(url.protocol == URLProtocol.HTTPS || (url.protocol == URLProtocol.HTTP && url.host in listOf("localhost", "127.0.0.1", "10.0.2.2", "::1"))) {
            "Utilisez HTTPS, ou HTTP pour localhost / 10.0.2.2 en développement."
        }
        require(url.user.isNullOrBlank() && url.password.isNullOrBlank() && url.parameters.isEmpty() && url.fragment.isEmpty()) { "URL API invalide" }
        authEmulatorUrl?.let {
            val emulator=Url(it)
            require(emulator.protocol==URLProtocol.HTTP && emulator.host in listOf("127.0.0.1","localhost") && emulator.encodedPath in listOf("", "/") && emulator.user==null && emulator.password==null && emulator.parameters.isEmpty() && emulator.fragment.isEmpty()) {"Auth emulator must be a local HTTP origin"}
            require(url.protocol==URLProtocol.HTTP && url.host in listOf("127.0.0.1","localhost")) {"Auth emulator requires a local backend"}
        }
        require(firebaseApiKey.isNotBlank()) { "Clé API Web Firebase requise" }
    }
}
class ApiFailure(val status: Int, message: String, val code: String? = null): Exception(message)
class AuthSession(val uid: String, var idToken: String, var refreshToken: String, var expiresAt: Long)

/** Tokens remain in memory; never attach them to image URLs or Firebase API-key requests. */
class TinderApi(val config: ConnectionConfig, private val http: HttpClient = createHttpClient()) {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    var session: AuthSession? = null
        private set
    private val refreshMutex = Mutex()
    init { config.validate() }
    companion object {
        fun createHttpClient() = HttpClient {
            expectSuccess = false
            followRedirects = false
            install(HttpTimeout) { requestTimeoutMillis = 20000; connectTimeoutMillis = 10000 }
        }
    }
    fun close() { session = null; http.close() }
    fun signOut() { session = null }
    private fun now() = Clock.System.now().epochSeconds
    private fun authUrl(host: String, path: String): String = config.authEmulatorUrl?.let {it.trimEnd('/')+"/"+host+path} ?: "https://"+host+path
    private suspend fun firebase(action: String, body: JsonObject): JsonObject {
        val response = http.post(authUrl("identitytoolkit.googleapis.com","/v1/accounts:$action")) {
            parameter("key", config.firebaseApiKey)
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }
        val text = response.bodyAsText()
        if (!response.status.isSuccess()) {
            val code = runCatching {
                json.parseToJsonElement(text).jsonObject["error"]?.jsonObject
                    ?.get("message")?.jsonPrimitive?.content?.substringBefore(':')?.trim()
            }.getOrNull()
            if (action == "sendOobCode" && code == "EMAIL_NOT_FOUND") return buildJsonObject {}
            val message = when (code) {
                "INVALID_LOGIN_CREDENTIALS", "INVALID_PASSWORD", "EMAIL_NOT_FOUND" ->
                    "L’adresse e-mail ou le mot de passe est incorrect."
                "EMAIL_EXISTS" -> "Cette adresse e-mail est déjà utilisée. Essayez de vous connecter."
                "INVALID_EMAIL" -> "Vérifiez votre adresse e-mail."
                "WEAK_PASSWORD" -> "Choisissez un mot de passe d’au moins six caractères."
                "USER_DISABLED" -> "Ce compte est désactivé."
                "TOO_MANY_ATTEMPTS_TRY_LATER" -> "Trop de tentatives. Réessayez dans quelques minutes."
                else -> "Le service est momentanément indisponible. Réessayez dans quelques instants."
            }
            throw ApiFailure(response.status.value, message)
        }
        return json.parseToJsonElement(text).jsonObject
    }
    suspend fun signIn(email: String, password: String, create: Boolean = false) {
        val data = firebase(if(create) "signUp" else "signInWithPassword", buildJsonObject {
            put("email",email.trim());put("password",password);put("returnSecureToken",true)
        })
        session = AuthSession(data.getValue("localId").jsonPrimitive.content, data.getValue("idToken").jsonPrimitive.content,
            data.getValue("refreshToken").jsonPrimitive.content, now() + data.getValue("expiresIn").jsonPrimitive.content.toLong())
    }
    suspend fun resetPassword(email: String) {
        firebase("sendOobCode", buildJsonObject {put("requestType","PASSWORD_RESET");put("email",email.trim())})
    }
    private suspend fun token(rejected: String? = null): String = refreshMutex.withLock {
        val current = session ?: throw ApiFailure(401,"Reconnectez-vous pour continuer.")
        if (current.expiresAt > now()+60 && (rejected == null || current.idToken != rejected)) return@withLock current.idToken
        val response = http.submitForm(authUrl("securetoken.googleapis.com","/v1/token")+"?key=${config.firebaseApiKey.encodeURLParameter()}", parameters {
            append("grant_type","refresh_token");append("refresh_token",current.refreshToken)
        })
        if (!response.status.isSuccess()) {
            if (response.status.value in 400..499) session = null
            throw ApiFailure(response.status.value,"La session n’a pas pu être renouvelée. Réessayez ou reconnectez-vous.")
        }
        val data = json.parseToJsonElement(response.bodyAsText()).jsonObject
        if (session !== current) throw ApiFailure(401,"Session fermée")
        current.idToken = data.getValue("id_token").jsonPrimitive.content
        current.refreshToken = data.getValue("refresh_token").jsonPrimitive.content
        current.expiresAt = now() + data.getValue("expires_in").jsonPrimitive.content.toLong()
        current.idToken
    }
    private suspend fun request(method: HttpMethod, path: String, body: JsonElement? = null): String {
        suspend fun execute(bearer: String) = http.request(config.apiUrl.trimEnd('/') + path) {
            this.method = method
            bearerAuth(bearer)
            if (body != null) {contentType(ContentType.Application.Json);setBody(body.toString())}
        }
        val bearer = token()
        var response = execute(bearer)
        if (response.status == HttpStatusCode.Unauthorized) response = execute(token(rejected=bearer))
        val text = response.bodyAsText()
        if (!response.status.isSuccess()) {
            val code = runCatching { json.parseToJsonElement(text).jsonObject["error"]?.jsonPrimitive?.content }.getOrNull()
            val message = when (response.status.value) {
                400, 422 -> "Vérifiez les informations saisies et réessayez."
                401 -> "Reconnectez-vous pour continuer."
                403, 404 -> "Ce contenu n’est plus accessible."
                409 -> "Cette action est indisponible. Actualisez la page puis réessayez."
                429 -> "Veuillez patienter quelques instants avant de réessayer."
                else -> if (method == HttpMethod.Post && path.endsWith("/messages"))
                    "Impossible d’envoyer le message pour le moment. Réessayez dans la conversation."
                else "Impossible de terminer cette action pour le moment. Réessayez dans quelques instants."
            }
            throw ApiFailure(response.status.value, message, code)
        }
        return text
    }
    private fun id(value: String): String {require(value.isNotBlank() && '/' !in value);return value.encodeURLPathPart()}
    suspend fun searchCities(query: String): List<CityResult> {
        require(query.trim().length in 2..100) {"Saisissez au moins deux caractères."}
        val response=http.get("https://geocoding-api.open-meteo.com/v1/search") {
            parameter("name",query.trim());parameter("count",8);parameter("language","fr")
        }
        if(!response.status.isSuccess()) throw ApiFailure(response.status.value,"Recherche de ville indisponible. Réessayez.")
        return json.decodeFromString<CitySearchResponse>(response.bodyAsText()).results
    }
    suspend fun recommend(question: String, cursor: String? = null): RecommendationResponse = json.decodeFromString(request(HttpMethod.Post,"/api/recommendations",json.encodeToJsonElement(RecommendationRequest(question,cursor))))
    suspend fun help(question: String): HelpResponse = json.decodeFromString(request(HttpMethod.Post,"/api/help",json.encodeToJsonElement(HelpRequest(question))))
    suspend fun verification(): VerificationState = json.decodeFromString(request(HttpMethod.Get, "/api/student-verification"))
    suspend fun feed(): List<CommunityPost> = json.decodeFromString(request(HttpMethod.Get, "/api/feed"))
    suspend fun publish(text: String): CommunityPost =
        json.decodeFromString(request(HttpMethod.Post, "/api/feed", json.encodeToJsonElement(NewPost(text))))

    suspend fun submitProof(photo: PickedPhoto): VerificationState {
        require(photo.bytes.size in 1..MAX_PICKED_PHOTO_BYTES)
        suspend fun send(bearer: String) = http.post(config.apiUrl.trimEnd('/') + "/api/student-verification") {
            bearerAuth(bearer)
            contentType(ContentType.parse(photo.mimeType))
            setBody(photo.bytes)
        }
        val bearer = token()
        var response = send(bearer)
        if (response.status == HttpStatusCode.Unauthorized) response = send(token(rejected = bearer))
        if (response.status == HttpStatusCode.Conflict) return verification()
        if (!response.status.isSuccess()) throw ApiFailure(response.status.value, when (response.status.value) {
            400, 413, 415 -> "Choisissez une photo JPEG ou PNG lisible, recadrée sur le justificatif (5 Mo maximum)."
            else -> "Envoi interrompu. Vérifiez le statut de la demande avant de réessayer."
        })
        return json.decodeFromString(response.bodyAsText())
    }

    suspend fun me(): UserProfileResponse = json.decodeFromString(request(HttpMethod.Get,"/api/users/me"))
    suspend fun createProfile(value: CreateUserRequest) {request(HttpMethod.Post,"/api/users",json.encodeToJsonElement(value))}
    suspend fun updateProfile(value: UpdateUserRequest) {request(HttpMethod.Put,"/api/users/me",json.encodeToJsonElement(value))}
    suspend fun interests(values: List<String>) {request(HttpMethod.Put,"/api/users/me/interests",json.encodeToJsonElement(values))}
    suspend fun discovery(cursor: String? = null, interest: String? = null): DiscoveryResponse {
        val query = parameters {cursor?.let {append("cursor",it)};interest?.let {append("interest",it)}}.formUrlEncode()
        return json.decodeFromString(request(HttpMethod.Get,"/api/discovery" + if(query.isEmpty()) "" else "?$query"))
    }
    suspend fun swipe(uid: String, direction: String): SwipeResponse = json.decodeFromString(request(HttpMethod.Post,"/api/swipes",json.encodeToJsonElement(SwipeRequest(uid,direction))))
    suspend fun conversations(): List<ConversationResponse> = json.decodeFromString(request(HttpMethod.Get,"/api/conversations"))
    suspend fun messages(conversationId: String): List<MessageResponse> = json.decodeFromString(request(HttpMethod.Get,"/api/conversations/${id(conversationId)}/messages"))
    suspend fun send(conversationId: String, value: SendMessageRequest): MessageResponse = json.decodeFromString(request(HttpMethod.Post,"/api/conversations/${id(conversationId)}/messages",json.encodeToJsonElement(value)))
    suspend fun block(uid: String) {request(HttpMethod.Post,"/api/blocks",json.encodeToJsonElement(BlockRequest(uid)))}
    suspend fun report(uid: String, reason: String, details: String) {request(HttpMethod.Post,"/api/reports",json.encodeToJsonElement(ReportRequest(uid,reason,details.takeIf {it.isNotBlank()})))}
    suspend fun unmatch(matchId: String) {request(HttpMethod.Put,"/api/matches/${id(matchId)}/unmatch")}
    suspend fun addPhoto(url: String, order: Int, primary: Boolean): PhotoResponse = json.decodeFromString(request(HttpMethod.Post,"/api/users/me/photos",json.encodeToJsonElement(AddPhotoRequest(url,order,primary))))
    suspend fun uploadPhoto(bytes: ByteArray, mimeType: String, order: Int, primary: Boolean): PhotoResponse {
        require(bytes.isNotEmpty() && bytes.size <= MAX_PICKED_PHOTO_BYTES) { "La photo doit faire entre 1 octet et 5 Mo." }
        val query = parameters {
            append("displayOrder", order.toString())
            append("isPrimary", primary.toString())
        }.formUrlEncode()
        suspend fun execute(bearer: String) = http.post("${config.apiUrl.trimEnd('/')}/api/users/me/photos/upload?$query") {
            bearerAuth(bearer)
            contentType(ContentType.parse(mimeType))
            setBody(bytes)
        }
        val bearer = token()
        var response = execute(bearer)
        if (response.status == HttpStatusCode.Unauthorized) response = execute(token(rejected = bearer))
        val text = response.bodyAsText()
        if (!response.status.isSuccess()) {
            val message = when (response.status.value) {
                400, 415 -> "Choisissez une image JPEG, PNG, WebP ou GIF."
                413 -> "Choisissez une photo de 5 Mo maximum."
                else -> "Impossible d’ajouter la photo pour le moment. Réessayez."
            }
            throw ApiFailure(response.status.value, message)
        }
        return json.decodeFromString(text)
    }
    suspend fun setPrimaryPhoto(photoId: String) {
        request(HttpMethod.Put, "/api/users/me/photos/${id(photoId)}/primary")
    }
    suspend fun fetchPhotoBytes(path: String): ByteArray {
        require(path.startsWith("/api/photos/")) { "Chemin photo invalide" }
        suspend fun execute(bearer: String) = http.prepareGet(config.apiUrl.trimEnd('/') + path) {
            bearerAuth(bearer)
        }.execute { response ->
            if (response.status == HttpStatusCode.Unauthorized) return@execute null
            if (!response.status.isSuccess()) throw ApiFailure(response.status.value, "Photo indisponible.")
            require((response.contentLength() ?: 0) <= MAX_PICKED_PHOTO_BYTES)
            val bytes = response.bodyAsChannel().readBuffer(MAX_PICKED_PHOTO_BYTES.toLong() + 1).readByteArray()
            require(bytes.size <= MAX_PICKED_PHOTO_BYTES)
            bytes
        }
        val bearer = token()
        return execute(bearer) ?: execute(token(rejected = bearer))
            ?: throw ApiFailure(401, "Session expirée.")
    }
    suspend fun deleteAccount() {request(HttpMethod.Delete,"/api/users/me")}
    suspend fun markRead(conversationId: String,messageId: String) {request(HttpMethod.Put,"/api/conversations/${id(conversationId)}/messages/${id(messageId)}/read")}
    suspend fun deletePhoto(photoId: String) {request(HttpMethod.Delete,"/api/users/me/photos/${id(photoId)}")}
}

@kotlinx.serialization.Serializable
 data class CityResult(val name: String,val latitude: Double,val longitude: Double,val country: String="",val admin1: String="") {
    val label: String get()=listOf(name,admin1,country).filter {it.isNotBlank()}.distinct().joinToString(", ")
}
@kotlinx.serialization.Serializable
private data class CitySearchResponse(val results: List<CityResult> = emptyList())
