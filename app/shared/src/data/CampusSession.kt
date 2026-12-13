package org.example.tinder.data

import io.github.jan.supabase.*
import io.github.jan.supabase.auth.*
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

/** Only the local gateway public key is provisioned. Never persist tokens in plaintext. */
internal class CampusSession(private val origin: String, private val http: HttpClient) {
    private var sdk: SupabaseClient? = null
    private suspend fun client(): SupabaseClient {
        sdk?.let { return it }
        val host = Url(origin).host
        require(host in setOf("localhost","10.0.2.2","127.0.0.1"))
        val config = http.get(origin.trimEnd('/') + "/api/mobile-config")
        if (config.status != HttpStatusCode.OK) throw ApiFailure(503, "Service étudiant indisponible.")
        val key = Json.parseToJsonElement(config.bodyAsText()).jsonObject.getValue("publishableKey").jsonPrimitive.content
        return createSupabaseClient("http://$host:54321", key) {
            install(Auth) {
                autoSaveToStorage = false
                autoLoadFromStorage = false
                alwaysAutoRefresh = false
            }
            install(Realtime)
        }.also { sdk = it }
    }

    private fun snapshot(client: SupabaseClient): AuthSession {
        val session = client.auth.currentSessionOrNull() ?: throw ApiFailure(401,"Confirmez votre adresse e-mail puis connectez-vous.")
        return AuthSession(requireNotNull(session.user).id, session.accessToken, session.refreshToken, session.expiresAt.epochSeconds)
    }

    suspend fun login(address: String, secret: String, create: Boolean): AuthSession {
        val client = client()
        try {
            if (create) client.auth.signUpWith(Email) { email = address; password = secret }
            else client.auth.signInWith(Email) { email = address; password = secret }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { throw ApiFailure(400, "Connexion impossible. Vérifiez votre adresse, le mot de passe et la confirmation de votre e-mail.") }
        if (create && client.auth.currentSessionOrNull()==null)
            throw ApiFailure(401,"Saisissez le code envoyé à votre adresse e-mail.","confirmation")
        return snapshot(client)
    }

    suspend fun verify(address: String, code: String, newPassword: String?) {
        val auth = client().auth
        val purpose = if (newPassword==null) OtpType.Email.SIGNUP else OtpType.Email.RECOVERY
        try {
            auth.verifyEmailOtp(purpose, address, code)
            if (newPassword!=null) auth.updateUser { password = newPassword }
        } catch(e: CancellationException) { throw e }
        catch (_: Exception) { throw ApiFailure(400,"Le code est invalide ou expiré, ou le mot de passe a été refusé.") }
        finally { dispose(true) }
    }

    suspend fun recover(address: String) = client().auth.resetPasswordForEmail(address)

    suspend fun refresh(): AuthSession {
        val client = sdk ?: throw ApiFailure(401,"Reconnectez-vous.")
        client.auth.refreshCurrentSession()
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
