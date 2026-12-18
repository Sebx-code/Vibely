package com.sebxcode.vibely.data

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
import com.sebxcode.vibely.api.*
import kotlin.time.Clock

expect fun platformApiUrl(): String
expect fun platformAuthEmulatorUrl(): String?
internal expect fun HttpClientConfig<*>.configureLocalRouting()

data class ConnectionConfig(val apiUrl: String, val firebaseApiKey: String, val authEmulatorUrl: String? = platformAuthEmulatorUrl(), val useVibely: Boolean = false) {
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
        require(useVibely || firebaseApiKey.isNotBlank()) { "Clé API Web Firebase requise" }
    }
}
class ApiFailure(val status: Int, message: String, val code: String? = null): Exception(message)
class AuthSession(val uid: String, var idToken: String, var refreshToken: String, var expiresAt: Long)

/** Only the Supabase refresh token may be persisted, through the mobile vault. */
class VibelyApi(
    val config: ConnectionConfig,
    private val http: HttpClient = createHttpClient(),
    internal val vault: DeviceVault? = null
) {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    var session: AuthSession? = null
        private set
    private val imageCache = SessionImageCache()
    private val refreshMutex = Mutex()
    init { config.validate() }
    companion object {
        fun createHttpClient() = HttpClient {
            configureLocalRouting()
            expectSuccess = false
            followRedirects = false
            install(HttpTimeout) { requestTimeoutMillis = 20000; connectTimeoutMillis = 10000 }
        }
    }
    var english = false
    internal fun copy(fr: String, en: String) = if (english) en else fr
    val isVibely get() = config.useVibely
    private val campus = if (isVibely) CampusSession(config.apiUrl, http) { english } else null
    internal suspend fun reachable(): Boolean = try {
        http.get(config.apiUrl.trimEnd('/') + "/health") {
            timeout { requestTimeoutMillis = 4000 }
        }.status == HttpStatusCode.OK
    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
    catch (_: Exception) { false }

    suspend fun watchMessages(id: String, refresh: suspend () -> Unit) {
        campus?.watchMessages(id, refresh)
    }
    private var generation = 0L
    internal var storageIssue = false
        private set

    private fun saveToken(value: String?) {
        if (campus == null || vault == null) return
        storageIssue = try {
            vault.write(SESSION_KEY,value)
            false
        } catch (_: Exception) {
            if (value != null) runCatching { vault?.write(SESSION_KEY,null) }
            true
        }
    }

    private fun acceptSession(next: AuthSession, expected: Long) {
        if (generation != expected) throw ApiFailure(401,copy("Session fermée.", "Signed out."))
        check(next.refreshToken.isNotBlank())
        saveToken(next.refreshToken)
        session = next
    }

    private suspend fun renew(token: String, expected: Long): AuthSession {
        val next = try {
            requireNotNull(campus).renew(token)
        } catch (e: ApiFailure) {
            if (e.code == "invalid_refresh" && generation == expected) {
                signOut()
            }
            throw e
        }
        acceptSession(next,expected)
        return next
    }

    internal suspend fun restoreSession(): Boolean = refreshMutex.withLock {
        if (campus == null || vault == null) return@withLock false
        if (session != null) return@withLock true
        val saved = vault.read(SESSION_KEY) ?: return@withLock false
        renew(saved,generation)
        true
    }

    fun close() { generation++; imageCache.clear(); session = null; campus?.dispose(false); http.close() }
    internal var onSignOut: (() -> Unit)? = null

    fun signOut() {
        onSignOut?.invoke()
        generation++
        saveToken(null)
        if (campus != null) runCatching { vault?.write(OUTBOX_KEY,null) }.onFailure { storageIssue = true }
        imageCache.clear()
        session = null
        campus?.dispose(true)
    }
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
        imageCache.clear()
        campus?.let {
            val expected = generation
            refreshMutex.withLock { acceptSession(it.login(email.trim(),password,create),expected) }
            return
        }
        val data = firebase(if(create) "signUp" else "signInWithPassword", buildJsonObject {
            put("email",email.trim());put("password",password);put("returnSecureToken",true)
        })
        session = AuthSession(data.getValue("localId").jsonPrimitive.content, data.getValue("idToken").jsonPrimitive.content,
            data.getValue("refreshToken").jsonPrimitive.content, now() + data.getValue("expiresIn").jsonPrimitive.content.toLong())
    }
    suspend fun confirmCode(email: String, code: String, password: String?) {
        requireNotNull(campus).verify(email.trim(),code,password)
    }
    suspend fun resetPassword(email: String) {
        campus?.let { it.recover(email.trim()); return }
        firebase("sendOobCode", buildJsonObject {put("requestType","PASSWORD_RESET");put("email",email.trim())})
    }
    private suspend fun token(rejected: String? = null): String = refreshMutex.withLock {
        val current = session ?: throw ApiFailure(401,copy("Reconnectez-vous pour continuer.", "Sign in again to continue."))
        if (current.expiresAt > now()+60 && (rejected == null || current.idToken != rejected)) return@withLock current.idToken
        if (campus != null) return@withLock renew(current.refreshToken,generation).idToken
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
            header(HttpHeaders.AcceptLanguage, if (english) "en" else "fr")
            bearerAuth(bearer)
            if (body != null) {contentType(ContentType.Application.Json);setBody(body.toString())}
        }
        val expected = generation
        var bearer = token()
        var response = recoverRead(method, { generation == expected }, {
            it.status.value in 502..504 && it.headers[HttpHeaders.RetryAfter] == null
        }) { execute(bearer) }
        if (response.status == HttpStatusCode.Unauthorized && generation == expected) {
            bearer = token(rejected = bearer)
            response = execute(bearer)
        }
        if (generation != expected) throw ApiFailure(401,copy("Session fermée.", "Signed out."))
        if (campus != null && response.status == HttpStatusCode.Unauthorized && session?.idToken == bearer) signOut()
        val text = response.bodyAsText()
        if (!response.status.isSuccess()) {
            val code = runCatching { json.parseToJsonElement(text).jsonObject["error"]?.jsonPrimitive?.content }.getOrNull()
            val message = when (response.status.value) {
                400, 422 -> copy("Vérifiez les informations saisies et réessayez.", "Check what you entered and try again.")
                401 -> copy("Reconnectez-vous pour continuer.", "Sign in again to continue.")
                403, 404 -> copy("Ce contenu n’est plus accessible.", "This content is no longer available.")
                409 -> copy("Cette action est indisponible. Actualisez la page puis réessayez.", "Refresh and try again.")
                429 -> copy("Veuillez patienter quelques instants avant de réessayer.", "Wait a moment before trying again.")
                else -> if (method == HttpMethod.Post && path.endsWith("/messages"))
                    copy("Impossible d’envoyer le message pour le moment. Réessayez dans la conversation.", "Couldn’t send the message. Try again in the chat.")
                else copy("Impossible de terminer cette action pour le moment. Réessayez dans quelques instants.", "Couldn’t complete the action. Try again in a moment.")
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
    private val verificationPath get() = if (isVibely) "/api/age-verification" else "/api/student-verification"
    suspend fun verification(): VerificationState = json.decodeFromString(request(HttpMethod.Get, verificationPath))
    suspend fun feed(before: String? = null): List<CommunityPost> =
        json.decodeFromString(request(HttpMethod.Get, "/api/feed" + (before?.let { "?before=" + id(it) } ?: "")))
    private fun pushBody(platform: String, token: String, enabled: Boolean) = buildJsonObject {
        put("platform", platform)
        put("token", token)
        put("enabled", enabled)
    }

    internal suspend fun updatePush(platform: String, token: String, enabled: Boolean) {
        request(HttpMethod.Post, "/api/push", pushBody(platform, token, enabled))
    }

    // Logout clears the local session immediately. Never refresh or use a subsequent account here.
    internal suspend fun revokePush(platform: String, token: String, bearer: String) {
        val response = http.post(config.apiUrl.trimEnd('/') + "/api/push") {
            bearerAuth(bearer)
            contentType(ContentType.Application.Json)
            setBody(pushBody(platform, token, false).toString())
            timeout { requestTimeoutMillis = 5000 }
        }
        check(response.status.isSuccess())
    }

    suspend fun notifications(): List<ActivityNotice> =
        json.decodeFromString(request(HttpMethod.Get, "/api/notifications"))

    suspend fun readNotices(ids: List<String>) {
        require(ids.size in 1..50 && ids.distinct().size == ids.size)
        request(HttpMethod.Put, "/api/notifications/read", json.encodeToJsonElement(ReadNotices(ids)))
    }

    suspend fun savedFeed(before: String? = null): List<CommunityPost> =
        json.decodeFromString(request(HttpMethod.Get, "/api/feed/saved" + (before?.let { "?before=" + id(it) } ?: "")))
    suspend fun getPost(postId: String): CommunityPost =
        json.decodeFromString(request(HttpMethod.Get, "/api/feed/${id(postId)}"))
    suspend fun setSaved(postId: String, saved: Boolean) {
        request(if (saved) HttpMethod.Put else HttpMethod.Delete, "/api/feed/${id(postId)}/saved")
    }
    suspend fun circles(): List<CircleDto> = json.decodeFromString(request(HttpMethod.Get, "/api/circles"))
    suspend fun createCircle(name: String, description: String): CircleDto =
        json.decodeFromString(request(HttpMethod.Post, "/api/circles", json.encodeToJsonElement(NewCircle(name,description))))
    suspend fun circleFeed(id: String): List<CommunityPost> =
        json.decodeFromString(request(HttpMethod.Get, "/api/circles/${id(id)}/feed"))
    suspend fun publishInCircle(id: String, text: String, sensitive: Boolean = false): CommunityPost =
        json.decodeFromString(request(HttpMethod.Post, "/api/circles/${id(id)}/feed", json.encodeToJsonElement(NewPost(text, sensitive))))
    suspend fun invite(circleId: String, uid: String) { request(HttpMethod.Post,"/api/circles/${id(circleId)}/invite/${id(uid)}") }
    suspend fun acceptCircle(circleId: String) { request(HttpMethod.Post,"/api/circles/${id(circleId)}/accept") }
    suspend fun declineCircle(circleId: String) { request(HttpMethod.Post,"/api/circles/${id(circleId)}/decline") }
    suspend fun leaveCircle(circleId: String) { request(HttpMethod.Delete,"/api/circles/${id(circleId)}/membership") }
    suspend fun circleMembers(circleId: String): List<CircleMember> =
        json.decodeFromString(request(HttpMethod.Get,"/api/circles/${id(circleId)}/members"))
    suspend fun removeFromCircle(circleId: String, uid: String, invitation: Boolean) {
        val path = if (invitation) "invitations" else "members"
        request(HttpMethod.Delete,"/api/circles/${id(circleId)}/$path/${id(uid)}")
    }
    suspend fun changeCircleRole(circleId: String, uid: String, role: String) {
        request(HttpMethod.Put,"/api/circles/${id(circleId)}/members/${id(uid)}/role",json.encodeToJsonElement(CircleRoleChange(role)))
    }
    suspend fun requestFriend(uid: String) { request(HttpMethod.Post,"/api/friends/${id(uid)}") }
    suspend fun friendRequests(): List<UserResponse> = json.decodeFromString(request(HttpMethod.Get, "/api/friends/requests"))
    suspend fun acceptFriend(uid: String) { request(HttpMethod.Post,"/api/friends/${id(uid)}/accept") }
    suspend fun react(postId: String) { request(HttpMethod.Post,"/api/feed/${id(postId)}/reaction") }
    suspend fun comments(postId: String): List<CommunityPost> =
        json.decodeFromString(request(HttpMethod.Get,"/api/feed/${id(postId)}/comments"))
    suspend fun comment(postId: String,text: String,replyTo: String? = null,mentionOf: String? = null) {
        request(HttpMethod.Post,"/api/feed/${id(postId)}/comments",json.encodeToJsonElement(NewComment(text,replyTo,mentionOf)))
    }
    suspend fun reportPost(postId: String,reason: String) { request(HttpMethod.Post,"/api/feed/${id(postId)}/report",json.encodeToJsonElement(NewPost(reason))) }
    suspend fun publishVideo(text: String, bytes: ByteArray, sensitive: Boolean): CommunityPost {
        require(isPickedMp4(bytes))
        val response = http.post(config.apiUrl.trimEnd('/') + "/api/feed/video") {
            bearerAuth(token())
            header("X-Post-Caption", text.encodeURLParameter())
            header("X-Post-Sensitive", sensitive.toString())
            timeout { requestTimeoutMillis = 90_000 }
            contentType(ContentType.parse("video/mp4"))
            setBody(bytes)
        }
        if (!response.status.isSuccess()) throw ApiFailure(response.status.value,copy("Vidéo non publiée. Vérifie le format MP4 et la connexion.", "Couldn’t post. Check the MP4 format and connection."))
        return json.decodeFromString(response.bodyAsText())
    }

    suspend fun loadVideo(postId: String): ByteArray {
        val user = session?.uid ?: throw ApiFailure(401,"Session expirée")
        return http.prepareGet(config.apiUrl.trimEnd('/') + "/api/feed/${id(postId)}/video") {
            bearerAuth(token())
            timeout { requestTimeoutMillis = 90_000 }
        }.execute { response ->
            if (!response.status.isSuccess()) throw ApiFailure(response.status.value,"Vidéo indisponible")
            val bytes = response.bodyAsChannel().readBuffer(MAX_PICKED_VIDEO_BYTES.toLong()+1).readByteArray()
            require(session?.uid == user && isPickedMp4(bytes))
            bytes
        }
    }

    suspend fun publishAlbum(text: String, photos: List<Pair<PickedPhoto,String>>, sensitive: Boolean): CommunityPost {
        val body = packAlbum(NewPost(text,sensitive),photos.map { it.first.bytes },photos.map { it.second })
        val response = http.post(config.apiUrl.trimEnd('/') + "/api/feed/album") {
            bearerAuth(token())
            contentType(ContentType.Application.OctetStream)
            setBody(body)
        }
        if (!response.status.isSuccess()) throw ApiFailure(response.status.value,copy("Album non publié.", "Couldn’t post album."))
        return json.decodeFromString(response.bodyAsText())
    }

    suspend fun publishPhoto(text: String, photo: PickedPhoto, imageAlt: String = "", sensitive: Boolean = false): CommunityPost {
        require(photo.bytes.size in 1..MAX_PICKED_PHOTO_BYTES)
        val response = http.post(config.apiUrl.trimEnd('/') + "/api/feed/photo") {
            bearerAuth(token())
            header("X-Post-Caption", text.encodeURLParameter())
            if (imageAlt.isNotBlank()) header("X-Post-Alt", imageAlt.trim().encodeURLParameter())
            header("X-Post-Sensitive", sensitive.toString())
            contentType(ContentType.parse(photo.mimeType))
            setBody(photo.bytes)
        }
        if (!response.status.isSuccess()) throw ApiFailure(response.status.value,copy("Photo non publiée. Vérifiez le format et la connexion.", "Couldn’t post the photo. Check its format and your connection."))
        return json.decodeFromString(response.bodyAsText())
    }
    suspend fun publish(text: String, sensitive: Boolean = false): CommunityPost =
        json.decodeFromString(request(HttpMethod.Post, "/api/feed", json.encodeToJsonElement(NewPost(text, sensitive))))

    suspend fun submitProof(photo: PickedPhoto): VerificationState {
        require(photo.bytes.size in 1..MAX_PICKED_PHOTO_BYTES)
        suspend fun send(bearer: String) = http.post(config.apiUrl.trimEnd('/') + verificationPath) {
            bearerAuth(bearer)
            contentType(ContentType.parse(photo.mimeType))
            setBody(photo.bytes)
        }
        val bearer = token()
        var response = send(bearer)
        if (response.status == HttpStatusCode.Unauthorized) response = send(token(rejected = bearer))
        if (response.status == HttpStatusCode.Conflict) return verification()
        if (!response.status.isSuccess()) throw ApiFailure(response.status.value, when (response.status.value) {
            400, 413, 415 -> copy("Choisis une photo JPEG ou PNG lisible de ta date de naissance (5 Mo maximum).", "Choose a clear JPEG or PNG showing your birth date (up to 5 MB).")
            else -> copy("Envoi interrompu. Vérifiez le statut de la demande avant de réessayer.", "Upload interrupted. Check your request status before retrying.")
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
    suspend fun conversations(): List<ConversationResponse> = json.decodeFromString(request(HttpMethod.Get,"/api/conversations"))
    suspend fun messages(conversationId: String): List<MessageResponse> = json.decodeFromString(request(HttpMethod.Get,"/api/conversations/${id(conversationId)}/messages"))
    suspend fun send(conversationId: String, value: SendMessageRequest): MessageResponse = json.decodeFromString(request(HttpMethod.Post,"/api/conversations/${id(conversationId)}/messages",json.encodeToJsonElement(value)))
    internal suspend fun sendChatAttachment(chat: String, attachment: ChatAttachment): MessageResponse {
        require(isVibely)
        val version = generation
        suspend fun execute(bearer: String) = http.post(
            config.apiUrl.trimEnd('/') + "/api/conversations/${id(chat)}/messages/attachments/${attachment.kind.route}"
        ) {
            checkAttachmentSession(version)
            bearerAuth(bearer)
            header("X-Client-Message-Id", attachment.key)
            contentType(ContentType.parse(attachment.mime))
            setBody(attachment.bytes)
        }
        val bearer = token()
        var response = execute(bearer)
        if (response.status == HttpStatusCode.Unauthorized) {
            checkAttachmentSession(version)
            response = execute(token(rejected = bearer))
        }
        checkAttachmentSession(version)
        if (!response.status.isSuccess()) throw ApiFailure(response.status.value, when (response.status.value) {
            403, 404 -> copy("Cette conversation est indisponible.", "This conversation is unavailable.")
            400, 413, 415 -> copy("Ce fichier ou sa taille ne sont pas pris en charge.", "This file or its size is unsupported.")
            else -> copy("Envoi interrompu. Réessaie.", "Couldn’t send. Try again.")
        })
        return json.decodeFromString(response.bodyAsText())
    }

    internal suspend fun fetchChatAttachment(chat: String, message: String, kind: ChatMedia): ByteArray {
        require(isVibely)
        val version = generation
        suspend fun execute(bearer: String) = http.prepareGet(
            config.apiUrl.trimEnd('/') + "/api/conversations/${id(chat)}/messages/${id(message)}/attachment"
        ) {
            checkAttachmentSession(version)
            bearerAuth(bearer)
        }.execute { response ->
            if (response.status == HttpStatusCode.Unauthorized) return@execute null
            if (!response.status.isSuccess()) throw ApiFailure(response.status.value, copy("Pièce jointe indisponible.", "Attachment unavailable."))
            require(response.contentType()?.withoutParameters()?.toString() == kind.mime)
            require((response.contentLength() ?: 0) <= kind.downloadLimit)
            response.bodyAsChannel().readBuffer(kind.downloadLimit.toLong() + 1).readByteArray().also {
                require(it.size in 1..kind.downloadLimit)
            }
        }
        val bearer = token()
        val bytes = execute(bearer) ?: run {
            checkAttachmentSession(version)
            execute(token(rejected = bearer))
        } ?: throw ApiFailure(401, copy("Reconnecte-toi pour continuer.", "Sign in again to continue."))
        checkAttachmentSession(version)
        return bytes
    }

    private fun checkAttachmentSession(version: Long) {
        if (version != generation || session == null) throw ApiFailure(401, copy("Session fermée.", "Signed out."))
    }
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
        val user = session?.uid ?: throw ApiFailure(401,copy("Session expirée.", "Session expired."))
        return imageCache.load(user,path) { downloadPhoto(path) }
    }
    private suspend fun downloadPhoto(path: String): ByteArray {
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
        val bytes = execute(bearer) ?: execute(token(rejected = bearer))
            ?: throw ApiFailure(401, copy("Session expirée.", "Session expired."))
        return bytes
    }
    internal suspend fun exportAccount(): ByteArray {
        check(isVibely)
        return try {
            request(HttpMethod.Get, "/api/users/me/export").encodeToByteArray()
        } catch (failure: ApiFailure) {
            if (failure.code != "export_too_large") throw failure
            throw ApiFailure(
                failure.status,
                copy("L’export dépasse la taille maximale de l’application.", "Your export exceeds the app’s size limit."),
                failure.code,
            )
        }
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
