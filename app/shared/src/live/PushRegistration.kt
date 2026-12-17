package com.sebxcode.vibely.live

import androidx.compose.runtime.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.sebxcode.vibely.data.VibelyApi

private const val OWNER = "vibely.push.owner"
private const val TOKEN = "vibely.push.token"

internal class PushRegistration(private val api: VibelyApi) {
    private val lock = Mutex()
    private val vault get() = checkNotNull(api.vault)
    var requested by mutableStateOf(false)
        private set
    var pending by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    var revision by mutableIntStateOf(0)
        private set
    private var platform = ""

    fun consent(uid: String, enabled: Boolean) {
        if (api.session?.uid != uid || api.vault == null) return
        try {
            vault.write(OWNER, if (enabled) uid else null)
            requested = enabled
            pending = true
            failed = false
            revision++
        } catch (_: Exception) {
            failed = true
        }
    }

    suspend fun sync(uid: String, device: DeviceAlerts) = lock.withLock {
        platform = device.pushPlatform
        val version = revision
        fun current() = version == revision && api.session?.uid == uid
        if (!current() || api.vault == null || device.pushPlatform.isEmpty()) return@withLock
        try {
            val owner = vault.read(OWNER)
            requested = owner == uid && device.enabled(uid)
            if (owner != null && !requested) vault.write(OWNER, null)
            val previous = vault.read(TOKEN)
            if (!requested && previous == null) {
                pending = false
                failed = false
                return@withLock
            }
            pending = true
            val token = if (requested) device.pushToken() else null
            if (!current()) return@withLock
            if (previous != null && previous != token) {
                api.updatePush(device.pushPlatform, previous, false)
                vault.write(TOKEN, null)
            }
            if (!current()) return@withLock
            if (requested) {
                check(!token.isNullOrBlank())
                // Persist before sending, so a dropped response cannot strand a subscription.
                if (previous != token) vault.write(TOKEN, token)
                api.updatePush(device.pushPlatform, token, true)
            }
            if (current()) failed = false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (current()) failed = true
        } finally {
            if (current()) pending = false
        }
    }

    fun signOut(scope: CoroutineScope) {
        revision++
        requested = false
        pending = false
        failed = false
        if (api.vault == null) return
        runCatching { vault.write(OWNER, null) }
        val bearer = api.session?.idToken ?: return
        if (platform.isEmpty()) return
        scope.launch {
            lock.withLock {
                try {
                    val previous = vault.read(TOKEN) ?: return@withLock
                    if (vault.read(OWNER) != null) return@withLock
                    api.revokePush(platform, previous, bearer)
                    vault.write(TOKEN, null)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Retry with the next authenticated session on this device.
                }
            }
        }
    }
}
