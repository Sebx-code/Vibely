package com.sebxcode.vibely.live

import androidx.compose.runtime.*
import kotlinx.coroutines.CancellationException
import com.sebxcode.vibely.api.ActivityNotice
import com.sebxcode.vibely.data.ApiFailure
import com.sebxcode.vibely.data.VibelyApi

/** Preferences stay on this installation, scoped to the signed-in member. */
abstract class DeviceAlerts {
    var openRequested by mutableStateOf(false)
    open val pushPlatform: String = ""
    open suspend fun pushToken(): String? = null
    abstract fun enabled(uid: String): Boolean
    abstract fun enable(uid: String, result: (Boolean) -> Unit)
    abstract fun disable(uid: String)
    abstract fun display(title: String, body: String)
    abstract fun clear()
}

val LocalDeviceAlerts = staticCompositionLocalOf<DeviceAlerts?> { null }

internal class ActivityInbox(private val api: VibelyApi) {
    var items by mutableStateOf<List<ActivityNotice>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var unavailable by mutableStateOf(false)
        private set
    var accessDenied = false
        private set
    var opened by mutableStateOf(false)
    var refreshKey by mutableIntStateOf(0)
        private set
    val unread get() = items.count { !it.read }

    private var generation = 0L
    private var seen: Set<String>? = null
    private var newest = Long.MIN_VALUE

    fun clear() {
        generation++
        refreshKey++
        items = emptyList()
        accessDenied = false
        opened = false
        unavailable = false
        loading = false
        seen = null
        newest = Long.MIN_VALUE
    }

    fun remove(kind: String, targetId: String) {
        generation++
        loading = false
        items = items.filterNot { it.kind == kind && it.targetId == targetId }
        refreshKey++
    }

    // Ignore pre-login history, events already seen and replies in the currently open chat.
    internal fun reconcile(page: List<ActivityNotice>, activeChat: String?): ActivityNotice? {
        val known = seen
        val latest = page.distinctBy { it.id }.take(50)
        val next = if (known == null || opened) null else latest.firstOrNull {
            !it.read && it.createdAt >= newest && it.id !in known && !(it.kind == "MESSAGE" && it.targetId == activeChat)
        }
        newest = maxOf(newest, latest.maxOfOrNull { it.createdAt } ?: Long.MIN_VALUE)
        seen = (latest.map { it.id } + known.orEmpty()).distinct().take(200).toSet()
        items = latest
        return next
    }

    suspend fun refresh(activeChat: () -> String?): ActivityNotice? {
        val uid = api.session?.uid ?: return null
        val version = ++generation
        loading = true
        return try {
            val page = api.notifications()
            if (version != generation || api.session?.uid != uid) return null
            accessDenied = false
            unavailable = false
            reconcile(page, activeChat())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (version == generation) {
                unavailable = true
                accessDenied = e is ApiFailure && e.status == 403
                // Never retain names after the server has withdrawn access.
                if (e is ApiFailure && e.status in 401..403) items = emptyList()
            }
            null
        } finally {
            if (version == generation) loading = false
        }
    }

    suspend fun markRead(notices: List<ActivityNotice>) {
        val ids = notices.filterNot { it.read }.map { it.id }.distinct()
        if (ids.isEmpty()) return
        val uid = api.session?.uid ?: return
        val current = ++generation
        loading = false
        api.readNotices(ids)
        if (current == generation && uid == api.session?.uid) {
            items = items.map { if (it.id in ids) it.copy(read = true) else it }
        }
    }
}

internal fun alertTitle(kind: String, english: Boolean): String = when (kind) {
    "MESSAGE" -> if (english) "New message" else "Nouveau message"
    "CIRCLE" -> if (english) "Circle invitation" else "Invitation à un cercle"
    "FRIEND" -> if (english) "Friend request" else "Demande d’amitié"
    "REPLY" -> if (english) "New reply" else "Nouvelle réponse"
    "MENTION" -> if (english) "New mention" else "Nouvelle mention"
    "COMMENT" -> if (english) "New comment" else "Nouveau commentaire"
    "REACTION" -> if (english) "New reaction" else "Nouvelle réaction"
    else -> if (english) "New activity" else "Du nouveau sur Vibely"
}
