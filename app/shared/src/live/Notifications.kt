package com.sebxcode.vibely.live

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import com.sebxcode.vibely.api.ActivityNotice
import com.sebxcode.vibely.api.CommunityPost
import com.sebxcode.vibely.data.ApiFailure
import com.sebxcode.vibely.ui.*

@Composable
internal fun SyncInbox(state: LiveState) {
    val inbox = state.inbox
    val uid = state.api.session?.uid ?: return
    val device = LocalDeviceAlerts.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val english by rememberUpdatedState(LocalEnglish.current)
    LaunchedEffect(uid, lifecycle, device, state.push.revision) {
        if (device != null) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (state.api.session?.uid == uid) {
                state.push.sync(uid, device)
                delay(if (state.push.failed) 60_000L else 3_600_000L)
            }
        }
    }
    DisposableEffect(uid, device) { onDispose { device?.clear() } }
    LaunchedEffect(device?.openRequested) {
        if (device?.openRequested == true) {
            device.openRequested = false
            device.clear()
            inbox.opened = true
        }
    }
    if (inbox.opened) NotificationCenter(state)
    LaunchedEffect(uid, lifecycle, inbox.refreshKey, inbox.opened, state.saveData) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                if (!state.busy) {
                    val event = inbox.refresh {
                        if (state.destination == Destination.Messages) state.selected?.id else null
                    }
                    if (state.api.session == null) {
                        state.authenticated = false
                        break
                    }
                    if (inbox.accessDenied && !state.busy && state.api.session?.uid == uid) {
                        state.action { state.loadAccount() }
                    }
                    if (event != null && !inbox.opened && device?.enabled(uid) == true) {
                        device.display(alertTitle(event.kind, english),
                            if (english) "Open Vibely to see what’s new." else "Ouvre Vibely pour voir ce qui se passe.")
                    }
                }
                delay(when {
                    state.busy -> 1500L
                    state.saveData || inbox.unavailable -> 90_000L
                    else -> 30_000L
                })
            }
        }
    }
}

@Composable
internal fun NotificationBell(state: LiveState) {
    val inbox = state.inbox
    val count = inbox.unread
    val device = LocalDeviceAlerts.current
    val label = if (count == 0) t("Notifications", "Notifications")
        else t("Notifications non lues, $count", "Unread notifications, $count")
    IconButton(onClick = {
        device?.clear()
        state.error = null
        inbox.opened = true
    }, enabled = !state.busy, modifier = Modifier.semantics { contentDescription = label }) {
        BadgedBox(badge = {
            if (count > 0) Badge(containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.clearAndSetSemantics { }) {
                Text(count.toString())
            }
        }) { Glyph("bell", filled = inbox.opened) }
    }
}

@Composable
private fun NotificationCenter(state: LiveState) {
    val inbox = state.inbox
    var detail by remember { mutableStateOf<CommunityPost?>(null) }
    val close = { inbox.opened = false }
    PostSheet(close, state.busy) {
        val post = detail
        if (post != null) {
            VTextButton({ detail = null }, enabled = !state.busy) { Text("← " + t("Notifications", "Notifications")) }
            Text(post.author, style = MaterialTheme.typography.titleLarge)
            Text(postTime(post.publishedAt), color = MaterialTheme.colorScheme.onSurfaceVariant)
            PostBody(state, post) { PostComments(state, post.id) }
            state.error?.let { Notice(it, Tone.Error) }
            return@PostSheet
        }
        Text(t("Notifications", "Notifications"), style = MaterialTheme.typography.headlineMedium)
        AlertPreference(state)
        HorizontalDivider()
        if (inbox.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (inbox.unavailable) {
            Text(t("Actualisation impossible.", "Couldn’t refresh notifications."))
            VTextButton({ state.action { inbox.refresh { null } } }, enabled = !state.busy && !inbox.loading) {
                Text(t("Réessayer", "Retry"))
            }
        }
        state.error?.let { Notice(it, Tone.Error) }
        if (inbox.items.isEmpty() && !inbox.loading && !inbox.unavailable) {
            Text(t("Rien pour le moment. Tes invitations, messages et réactions apparaîtront ici.",
                "Nothing yet. Your invitations, messages and reactions will appear here."))
        }
        if (inbox.unread > 0) VTextButton({
            val displayed = inbox.items
            state.action { inbox.markRead(displayed) }
        }, enabled = !state.busy && !inbox.loading) { Text(t("Tout marquer comme lu", "Mark all as read")) }

        inbox.items.forEach { item ->
            key(item.id) {
                NoticeRow(item, !state.busy && !inbox.loading) {
                    state.action {
                        when (item.kind) {
                            "MESSAGE" -> {
                                val conversations = state.api.conversations()
                                val chat = conversations.firstOrNull { it.id == item.targetId }
                                    ?: throw ApiFailure(404, state.api.copy("Discussion indisponible.", "Chat unavailable."))
                                val messages = state.api.messages(chat.id)
                                inbox.markRead(listOf(item))
                                state.conversations = conversations
                                state.messages[chat.id] = messages
                                state.selected = chat
                                state.navigateTo(Destination.Messages)
                                close()
                            }
                            "FRIEND", "CIRCLE" -> {
                                inbox.markRead(listOf(item))
                                state.noticeTarget = item
                                state.navigateTo(if (item.kind == "CIRCLE") Destination.Circles else Destination.Explore)
                                close()
                            }
                            "COMMENT", "REACTION", "REPLY", "MENTION" -> {
                                val opened = state.api.getPost(item.targetId)
                                inbox.markRead(listOf(item))
                                detail = opened
                            }
                            else -> inbox.markRead(listOf(item))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticeRow(item: ActivityNotice, enabled: Boolean, click: () -> Unit) {
    val v = MaterialTheme.vibe
    val name = item.actorName
    val text = when (item.kind) {
        "MESSAGE" -> t("$name t’a envoyé un message.", "$name sent you a message.")
        "FRIEND" -> t("$name veut t’ajouter en ami.", "$name sent you a friend request.")
        "CIRCLE" -> t("Tu es invité dans le cercle « $name ».", "You’re invited to join “$name”.")
        "REPLY" -> t("$name a répondu à ton commentaire.", "$name replied to your comment.")
        "MENTION" -> t("$name t’a mentionné dans un commentaire.", "$name mentioned you in a comment.")
        "COMMENT" -> t("$name a commenté ton post.", "$name commented on your post.")
        "REACTION" -> t("$name a aimé ton post.", "$name liked your post.")
        else -> t("Nouvelle activité", "New activity")
    }
    val status = if (item.read) t("Lu", "Read") else t("Non lu", "Unread")
    Surface(onClick = click, enabled = enabled, shape = VibeShape.action,
        color = if (item.read) MaterialTheme.colorScheme.surface else v.selection,
        modifier = Modifier.fillMaxWidth().semantics { stateDescription = status }) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            InitialAvatar(name, 40.dp)
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (item.read) FontWeight.Normal else FontWeight.SemiBold)
                val date = kotlin.time.Instant.fromEpochMilliseconds(item.createdAt + 3_600_000L).toString()
                Text(date.substring(8,10) + "/" + date.substring(5,7) + " · " + postTime(item.createdAt),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!item.read) Spacer(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
        }
    }
}

@Composable
private fun AlertPreference(state: LiveState) {
    val alerts = LocalDeviceAlerts.current ?: return
    val uid = state.api.session?.uid ?: return
    var enabled by remember(uid) { mutableStateOf(alerts.enabled(uid)) }
    var pending by remember(uid) { mutableStateOf(false) }
    var refused by remember(uid) { mutableStateOf(false) }
    val label = t("Alertes sur ce téléphone", "Alerts on this phone")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Text(if (refused) t("Autorise les notifications dans les réglages du téléphone, puis réessaie.",
                "Allow notifications in your phone settings, then try again.")
            else t("Quand Vibely est ouverte. Les noms et les messages restent privés.",
                "While Vibely is open. Names and messages stay private."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        VSwitch(enabled, { requested ->
            if (!requested) {
                state.push.consent(uid, false)
                alerts.disable(uid)
                enabled = false
                refused = false
            } else {
                pending = true
                alerts.enable(uid) { granted ->
                    pending = false
                    enabled = granted
                    refused = !granted
                }
            }
        }, modifier = Modifier.semantics { contentDescription = label }, enabled = !pending)
    }
    val push = state.push
    if (alerts.pushPlatform.isNotEmpty() && state.api.vault != null && (enabled || push.failed)) {
        val pushLabel = t("Même quand Vibely est fermée", "Even when Vibely is closed")
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(pushLabel, style = MaterialTheme.typography.titleMedium)
                Text(when {
                    push.failed && !push.requested -> t("Désactivation à confirmer dès la reconnexion.",
                        "Waiting for a connection to confirm deactivation.")
                    push.failed -> t("Activation impossible pour le moment. Nouvel essai automatique.",
                        "Couldn’t activate yet. We’ll retry automatically.")
                    push.pending -> t("Synchronisation…", "Syncing…")
                    else -> t("Les alertes à distance ne contiennent ni nom ni message.",
                        "Push alerts contain no names or messages.")
                }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            VSwitch(push.requested, { push.consent(uid, it) },
                modifier = Modifier.semantics { contentDescription = pushLabel }, enabled = enabled)
        }
    }
}
