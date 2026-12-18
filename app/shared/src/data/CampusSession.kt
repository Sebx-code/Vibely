package com.sebxcode.vibely.data

import io.github.jan.supabase.*
import io.github.jan.supabase.auth.*
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.realtime.*
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.*

internal const val BETA_AUTH = "https://jjrccndwxqgcvgwihtil.supabase.co"

internal fun authEndpoint(origin: String, configured: String, advertised: String?): String {
    val url = Url(origin)
    if (url.protocol == URLProtocol.HTTP) {
        require(url.host in setOf("localhost","10.0.2.2","127.0.0.1") && advertised == null)
        return "http://${url.host}:54321"
    }
    require(origin == configured && url.protocol == URLProtocol.HTTPS && advertised == BETA_AUTH)
    return BETA_AUTH
}

/** Only the public client key is provisioned. Never persist tokens in plaintext. */
internal class CampusSession(private val origin: String, private val http: HttpClient, private val english: () -> Boolean = { false }) {
    private fun copy(fr: String, en: String) = if (english()) en else fr
    private var sdk: SupabaseClient? = null
    private suspend fun client(): SupabaseClient {
        sdk?.let { return it }
        val configured = platformApiUrl().trimEnd('/')
        val local = Url(origin).protocol == URLProtocol.HTTP
        if (local) authEndpoint(origin,configured,null)
        else require(origin == configured && Url(origin).protocol == URLProtocol.HTTPS)
        val config = http.get(origin.trimEnd('/') + "/api/mobile-config")
        val unavailable = copy("Le service de connexion est momentanément indisponible. Réessayez dans quelques instants.", "Sign-in is temporarily unavailable. Try again shortly.")
        if (config.status != HttpStatusCode.OK) throw ApiFailure(503, unavailable)
        val body = config.bodyAsText()
        val configJson = try {
            Json.parseToJsonElement(body).jsonObject
        } catch (_: IllegalArgumentException) { throw ApiFailure(503,unavailable) }
        val key = configJson["publishableKey"] as? JsonPrimitive
        if (key == null || !key.isString || key.content.isBlank() ||
            (!local && !key.content.startsWith("sb_publishable_"))) throw ApiFailure(503, unavailable)
        val endpoint = try {
            authEndpoint(origin,configured,(configJson["supabaseUrl"] as? JsonPrimitive)?.content)
        } catch (_: IllegalArgumentException) { throw ApiFailure(503,unavailable) }
        return createSupabaseClient(endpoint, key.content) {
            httpEngine = http.engine
            install(Auth) {
                autoSaveToStorage = false
                autoLoadFromStorage = false
                alwaysAutoRefresh = false
            }
            install(Realtime)
        }.also { sdk = it }
    }

    private fun snapshot(client: SupabaseClient): AuthSession {
        val session = client.auth.currentSessionOrNull() ?: throw ApiFailure(401,copy("Confirmez votre adresse e-mail puis connectez-vous.", "Confirm your email and sign in."))
        return AuthSession(requireNotNull(session.user).id, session.accessToken, session.refreshToken, session.expiresAt.epochSeconds)
    }

    suspend fun login(address: String, secret: String, create: Boolean): AuthSession {
        val client = client()
        try {
            if (create) client.auth.signUpWith(Email) { email = address; password = secret }
            else client.auth.signInWith(Email) { email = address; password = secret }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            if (e !is RestException || e.response.status.value >= 500)
                throw ApiFailure(503,copy("Connexion interrompue. Vérifie ton réseau et réessaie.", "Connection interrupted. Check your network and try again."))
            if (e.response.status.value == 429)
                throw ApiFailure(429,copy("Trop de tentatives. Patiente avant de réessayer.", "Too many attempts. Wait before trying again."))
            throw ApiFailure(400,copy("Connexion impossible. Vérifiez votre adresse, le mot de passe et la confirmation de votre e-mail.", "Check your email and password, and make sure you’ve confirmed your address.")) }
        if (create && client.auth.currentSessionOrNull()==null)
            throw ApiFailure(401,copy("Saisissez le code envoyé à votre adresse e-mail.", "Enter the code sent to your email."),"confirmation")
        return snapshot(client)
    }

    suspend fun verify(address: String, code: String, newPassword: String?) {
        val auth = client().auth
        val purpose = if (newPassword==null) OtpType.Email.SIGNUP else OtpType.Email.RECOVERY
        try {
            auth.verifyEmailOtp(purpose, address, code)
            if (newPassword!=null) auth.updateUser { password = newPassword }
        } catch(e: CancellationException) { throw e }
        catch (e: Exception) {
            if (e !is RestException || e.response.status.value >= 500)
                throw ApiFailure(503,copy("Connexion interrompue. Vérifie ton réseau et réessaie.", "Connection interrupted. Check your network and try again."))
            if (e.response.status.value == 429)
                throw ApiFailure(429,copy("Trop de tentatives. Patiente avant de réessayer.", "Too many attempts. Wait before trying again."))
            throw ApiFailure(400,copy("Le code est invalide ou expiré, ou le mot de passe a été refusé.", "The code is invalid or expired, or your password was rejected.")) }
        finally { dispose(true) }
    }

    suspend fun recover(address: String) = client().auth.resetPasswordForEmail(address)

    suspend fun renew(refreshToken: String): AuthSession {
        val client = client()
        val renewed = try {
            client.auth.refreshSession(refreshToken)
        } catch (e: RestException) {
            if (e.response.status.value in listOf(400,401,403,422))
                throw ApiFailure(401,copy("Session expirée. Reconnecte-toi.", "Session expired. Sign in again."),"invalid_refresh")
            throw ApiFailure(503,copy("Connexion interrompue.", "Connection interrupted."))
        }
        client.auth.importSession(renewed,autoRefresh = false)
        return snapshot(client)
    }

    suspend fun watchMessages(id: String, refresh: suspend () -> Unit) {
        require(id.matches(Regex("[0-9a-f-]{36}")))
        val client = sdk ?: return
        val channel = client.channel("discussion-$id")
        try {
            val updates = channel.postgresChangeFlow<PostgresAction>("public") {
                table = "messages"
                filter("conversation_id", FilterOperator.EQ, id)
            }
            // Channel membership can precede WAL replication. Reconcile this gap on every join.
            val ready = channel.systemFlow().filter { it.extension=="postgres_changes" && it.status=="ok" }
            coroutineScope {
                val changes = merge(ready.map { Unit }, updates.map { Unit }).conflate()
                launch(start=CoroutineStart.UNDISPATCHED) { changes.collect { refresh() } }
                channel.subscribe()
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { /* HTTP reconciliation remains active. */ }
        finally { withContext(NonCancellable) { runCatching { client.realtime.removeChannel(channel) } } }
    }

    fun dispose(revoke: Boolean) {
        val previous = sdk ?: return
        sdk = null
        CoroutineScope(Dispatchers.Default).launch {
            if (revoke) runCatching { withTimeout(5000) { previous.auth.signOut() } }
            previous.close()
        }
    }
}
