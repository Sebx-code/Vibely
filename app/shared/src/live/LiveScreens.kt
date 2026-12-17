package com.sebxcode.vibely.live

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.utils.io.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray
import com.sebxcode.vibely.data.MAX_PICKED_PHOTO_BYTES
import com.sebxcode.vibely.data.VibelyApi
import com.sebxcode.vibely.ui.*
import org.jetbrains.compose.resources.decodeToImageBitmap

val LocalVibelyApi = staticCompositionLocalOf<VibelyApi?> { null }

@Composable
internal fun LivePhoto(
    url: String?,
    name: String,
    modifier: Modifier = Modifier,
    avatarSize: Dp? = null,
    imageAlt: String? = null
) {
    val api = LocalVibelyApi.current
    var bitmap by remember(url,api) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(url) { mutableStateOf(false) }
    var attempt by remember(url) { mutableStateOf(0) }

    LaunchedEffect(url, attempt, api) {
        if (url == null) {
            failed = true
            return@LaunchedEffect
        }
        val isServerPhoto = url.startsWith("/api/photos/")
        val isExternalHttps = url.startsWith("https://")
        if (!isServerPhoto && !isExternalHttps) {
            failed = true
            return@LaunchedEffect
        }
        failed = false
        try {
            val bytes = if (isServerPhoto) {
                val client = api ?: throw IllegalStateException("API non disponible")
                client.fetchPhotoBytes(url)
            } else {
                val http = VibelyApi.createHttpClient()
                try {
                    http.prepareGet(url).execute { response ->
                        require(response.status.isSuccess())
                        require((response.contentLength() ?: 0) <= MAX_PICKED_PHOTO_BYTES)
                        val data = response.bodyAsChannel().readBuffer(MAX_PICKED_PHOTO_BYTES.toLong() + 1).readByteArray()
                        require(data.size <= MAX_PICKED_PHOTO_BYTES)
                        data
                    }
                } finally {
                    http.close()
                }
            }
            val decoded = withContext(Dispatchers.Default) { bytes.decodeToImageBitmap() }
            bitmap = decoded
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }

    Box(
        modifier.clip(if (avatarSize == null) RoundedCornerShape(14.dp) else CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) {
            val description = if (avatarSize == null) imageAlt?.takeIf { it.isNotBlank() } ?: t("Photo de $name", "Photo of $name") else null
            Image(image, description, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else if (avatarSize != null) {
            InitialAvatar(name, avatarSize)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Glyph("Profile", modifier = Modifier.size(36.dp))
                val canRetry = url != null && (url.startsWith("https://") || url.startsWith("/api/photos/"))
                if (failed && canRetry) {
                    VTextButton({ attempt++ }) { Text(t("Réessayer", "Try again")) }
                } else if (failed) {
                    Text(t("Sans photo", "No photo"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                }
            }
        }
    }
}

internal fun formatMessageTime(iso: String): String {
    val instant = runCatching { kotlin.time.Instant.parse(iso) }.getOrNull()
    if (instant != null) return postTime(instant.toEpochMilliseconds())
    val timePart = iso.substringAfter('T', "")
    return if (timePart.length >= 5) timePart.substring(0, 5) else iso.take(10)
}

@Composable
fun LiveMessages(state: LiveState) {
    val selected = state.selected
    var search by remember { mutableStateOf("") }
    var safety by remember(selected?.id) { mutableStateOf(false) }

    if (selected == null) {
        val filtered = state.conversations.filter { it.otherUser.displayName.contains(search, true) }
        LazyColumn(
            Modifier.fillMaxSize().imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                VField(
                    search,
                    { search = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(t("Rechercher", "Search")) },
                    leadingIcon = { Glyph("search") },
                    singleLine = true
                )
            }
            if (state.conversations.isNotEmpty()) {
                item {
                    Text(t("Nouvelles connexions", "New connections"), style = MaterialTheme.typography.titleLarge)
                }
                item {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        state.conversations.take(10).forEach { conversation ->
                            val other = conversation.otherUser
                            Column(
                                Modifier.width(88.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(enabled = !state.busy) { state.open(conversation) }
                                    .padding(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LivePhoto(other.primaryPhotoPath, other.displayName, Modifier.size(56.dp), avatarSize = 56.dp)
                                Text(
                                    other.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    HorizontalDivider(Modifier.padding(top = 12.dp))
                }
            }
            if (filtered.isEmpty()) {
                item {
                    EmptyState(
                        if (search.isNotBlank()) t("Aucun résultat", "No results") else t("Aucune conversation", "No conversations"),
                        if (search.isNotBlank()) t("Essaie un autre prénom.", "Try another name.")
                        else t("Tes conversations apparaîtront ici.", "Your conversations will appear here.")
                    )
                }
            }
            items(filtered, key = { it.id }) { conversation ->
                val other = conversation.otherUser
                Surface(
                    onClick = { state.open(conversation) },
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LivePhoto(other.primaryPhotoPath, other.displayName, Modifier.size(56.dp), avatarSize = 56.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(other.displayName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                when {
                                    conversation.lastMessageType == "IMAGE" -> t("Photo", "Photo")
                                    conversation.lastMessageType == "AUDIO" -> t("Message vocal", "Voice message")
                                    sharedPostId(conversation.lastMessage) != null -> t("Publication partagée", "Shared post")
                                    else -> conversation.lastMessage ?: t("Démarrer la conversation", "Start a conversation")
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            conversation.lastMessageAt?.let { time ->
                                Text(
                                    formatMessageTime(time),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    val voicePlayback = key(selected.id, state.api.session?.uid) { rememberChatVoicePlayback(state) }
    val listState = rememberLazyListState()
    LaunchedEffect(selected.id) {
        while (true) {
            val visible = listState.layoutInfo.visibleItemsInfo.map { it.key.toString() }.toSet()
            state.markVisibleRead(selected.id, visible)
            delay(1500)
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconAction("back", t("Retour", "Back"), { state.selected = null })
                    val other = selected.otherUser
                    LivePhoto(other.primaryPhotoPath, other.displayName, Modifier.size(56.dp), avatarSize = 56.dp)
                    Text(
                        other.displayName,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Glyph("lock", modifier = Modifier.size(20.dp))
                        Text(
                            t("Conversation privée", "Private chat"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    VTextButton({ safety = true }) { Text(t("Sécurité", "Safety")) }
                }
            }
        }
        HorizontalDivider()
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            state = listState,
            reverseLayout = true,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(state.messages[selected.id].orEmpty(), key = { it.id }) { message ->
                val outgoing = message.senderId == state.api.session?.uid
                val time = formatMessageTime(message.sentAt)
                val bubbleShape = RoundedCornerShape(
                    topStart = 14.dp,
                    topEnd = 14.dp,
                    bottomStart = if (outgoing) 14.dp else 4.dp,
                    bottomEnd = if (outgoing) 4.dp else 14.dp
                )
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val postId = if (message.messageType == "TEXT") sharedPostId(message.content) else null
                    if (postId != null) SharedPostLink(state, postId)
                    else if (message.messageType == "IMAGE" && state.api.isVibely) ChatPhoto(state.api, message)
                    else if (message.messageType == "AUDIO" && state.api.isVibely) ChatVoiceMessage(state.api, message, voicePlayback)
                    else Text(
                        if (message.messageType == "TEXT") message.content else t("Pièce jointe", "Attachment"),
                        Modifier.padding(
                            start = if (outgoing) 24.dp else 0.dp,
                            end = if (outgoing) 0.dp else 24.dp
                        ).widthIn(max = 320.dp).clip(bubbleShape)
                            .background(if (outgoing) MaterialTheme.vibe.sent else MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (outgoing) MaterialTheme.vibe.onSent else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        when {
                            !outgoing -> time
                            message.readAt != null -> t("Lu · $time", "Read · $time")
                            else -> t("Envoyé · $time", "Sent · $time")
                        },
                        Modifier.padding(horizontal = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        state.failed[selected.id]?.let { pending ->
            val sending = state.sendingChat == selected.id
            val snippet = pending.content.take(60)
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (sending) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Glyph("info", MaterialTheme.colorScheme.error, Modifier.size(20.dp))
                    }
                    Text(
                        if (sending) t("Envoi en cours…", "Sending…")
                        else if (state.api.isVibely) t("En attente de connexion · $snippet", "Waiting for connection · $snippet")
                        else t("Envoi non confirmé : $snippet", "Couldn’t confirm delivery: $snippet"),
                        color = if (sending) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Row {
                    VTextButton({ state.send(selected.id, true) }, enabled = !state.busy) { Text(t("Réessayer", "Try again")) }
                    VTextButton({ state.cancelPending(selected.id) }, enabled = !state.busy) {
                        Text(t("Arrêter les tentatives", "Stop retrying"))
                    }
                }
            }
        }
        HorizontalDivider()
        if (state.api.isVibely && state.canParticipate) {
            key(selected.id, state.api.session?.uid) { ChatAttachmentComposer(state, selected.id, voicePlayback) }
        }
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VField(
                    state.drafts[selected.id].orEmpty(),
                    { state.drafts[selected.id] = it.take(2000) },
                    Modifier.weight(1f),
                    label = { Text(t("Ton message", "Your message")) },
                    maxLines = 4,
                    enabled = !state.busy
                )
                val sendLabel = t("Envoyer le message", "Send message")
                VButton(
                    { state.send(selected.id) },
                    Modifier.width(52.dp).semantics { contentDescription = sendLabel },
                    enabled = !state.busy && !state.drafts[selected.id].isNullOrBlank() && state.failed[selected.id] == null,
                    contentPadding = PaddingValues(0.dp)
                ) { Glyph("send", LocalContentColor.current) }
            }
        }
    }
    if (safety) {
        LiveSafety(state, selected.otherUser.uid, selected.otherUser.displayName) { safety = false }
    }
}

@Composable
internal fun LiveSafety(state: LiveState, uid: String, name: String, dismiss: () -> Unit) {
    var action by remember(uid) { mutableStateOf<String?>(null) }
    var reason by remember(uid) { mutableStateOf<String?>(null) }
    var details by remember(uid) { mutableStateOf("") }
    val reportReason = reason ?: t("Comportement inapproprié", "Inappropriate behavior")
    val currentAction = action
    val hasConnection = state.conversations.any { it.otherUser.uid == uid }
    val title = when (currentAction) {
        "report" -> t("Signaler ce profil", "Report this profile")
        "block" -> t("Bloquer ce profil", "Block this profile")
        "unmatch" -> t("Retirer la connexion", "Remove connection")
        else -> t("Sécurité", "Safety")
    }
    AppDialog(title, { if (!state.busy) dismiss() }) {
        Feedback(state)
        if (currentAction == null) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            VOutlinedButton({ action = "report" }, Modifier.fillMaxWidth(), enabled = !state.busy) {
                Text(t("Signaler", "Report"))
            }
            VTextButton({ action = "block" }, Modifier.fillMaxWidth(), enabled = !state.busy, destructive = true) {
                Text(t("Bloquer", "Block"))
            }
            if (hasConnection) {
                VTextButton({ action = "unmatch" }, Modifier.fillMaxWidth(), enabled = !state.busy) {
                    Text(t("Retirer la connexion", "Remove connection"))
                }
            }
        } else {
            if (currentAction == "report") {
                Text(t("Ton signalement sera transmis à la modération.", "The moderation team will receive your report."))
                VField(
                    reportReason, { reason = it.take(100) }, Modifier.fillMaxWidth(),
                    enabled = !state.busy, label = { Text(t("Motif", "Reason")) }
                )
                VField(
                    details, { details = it.take(if (state.api.isVibely) 390 else 1000) }, Modifier.fillMaxWidth(),
                    enabled = !state.busy, label = { Text(t("Détails facultatifs", "Optional details")) }
                )
            } else {
                Text(
                    if (currentAction == "block") t(
                        "Bloquer $name ? Vous ne pourrez plus échanger de messages.",
                        "Block $name? You won’t be able to message each other."
                    ) else t(
                        "Retirer ta connexion avec $name ? Vous perdrez tous les deux l’accès à la conversation.",
                        "Remove your connection with $name? You’ll both lose access to the conversation."
                    )
                )
            }
            VButton(
                { state.safety(uid, currentAction, reportReason, details, dismiss) },
                Modifier.fillMaxWidth(),
                enabled = !state.busy && reportReason.isNotBlank(),
                destructive = currentAction != "report"
            ) {
                Text(
                    when (currentAction) {
                        "report" -> t("Envoyer le signalement", "Send report")
                        "block" -> t("Bloquer", "Block")
                        else -> t("Retirer", "Remove")
                    }
                )
            }
            VTextButton({ action = null }, Modifier.fillMaxWidth(), enabled = !state.busy) {
                Text(t("Annuler", "Cancel"))
            }
        }
    }
}
