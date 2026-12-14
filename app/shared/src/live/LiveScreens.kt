package org.example.tinder.live

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.utils.io.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray
import org.example.tinder.api.*
import org.example.tinder.data.MAX_PICKED_PHOTO_BYTES
import org.example.tinder.data.TinderApi
import org.example.tinder.ui.*
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlin.math.abs

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay

val LocalTinderApi = staticCompositionLocalOf<TinderApi?> { null }

@Composable
internal fun LivePhoto(
    url: String?,
    name: String,
    modifier: Modifier = Modifier,
    avatarSize: Dp? = null,
    imageAlt: String? = null
) {
    val api = LocalTinderApi.current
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
                val http = TinderApi.createHttpClient()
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

private fun formatMessageTime(iso: String): String {
    val timePart = iso.substringAfter('T', "")
    return if (timePart.length >= 5) timePart.substring(0, 5) else iso.take(10)
}

@Composable
fun LiveMessages(state: LiveState) {
    val selected = state.selected
    var search by remember { mutableStateOf("") }
    var safety by remember { mutableStateOf(false) }

    if (selected == null) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                search,
                { search = it },
                Modifier.fillMaxWidth(),
                placeholder = { Text("Rechercher une conversation") },
                leadingIcon = { Glyph("search") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
            if (state.conversations.isNotEmpty()) {
                Text("Nouvelles connexions", style = MaterialTheme.typography.titleMedium)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    state.conversations.take(10).forEach { conv ->
                        Column(
                            Modifier.width(68.dp).clickable(enabled = !state.busy) { state.open(conv) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LivePhoto(
                                conv.otherUser.primaryPhotoPath,
                                conv.otherUser.displayName,
                                Modifier.size(62.dp).clip(CircleShape)
                            )
                            Text(
                                conv.otherUser.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
            val filtered = state.conversations.filter { it.otherUser.displayName.contains(search, true) }
            if (filtered.isEmpty()) {
                EmptyState(
                    if (search.isNotBlank()) "Aucun résultat" else "Aucune conversation",
                    if (search.isNotBlank()) "Essayez un autre prénom." else "Vos conversations apparaîtront ici."
                )
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(filtered, key = { it.id }) { conversation ->
                    Surface(
                        onClick = { if (!state.busy) state.open(conversation) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            LivePhoto(
                                conversation.otherUser.primaryPhotoPath,
                                conversation.otherUser.displayName,
                                Modifier.size(56.dp).clip(CircleShape)
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        conversation.otherUser.displayName,
                                        Modifier.weight(1f),
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    conversation.lastMessageAt?.let { ts ->
                                        Text(
                                            formatMessageTime(ts),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    conversation.lastMessage ?: "Commencer la conversation",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
        val listState=rememberLazyListState()
        LaunchedEffect(selected.id) {
            while(true) {
                val visible=listState.layoutInfo.visibleItemsInfo.map {it.key.toString()}.toSet()
                state.markVisibleRead(selected.id,visible)
                kotlinx.coroutines.delay(1500)
            }
        }
        Column(Modifier.fillMaxSize().imePadding()) {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconAction("back", "Retour", { state.selected = null })
                    LivePhoto(
                        selected.otherUser.primaryPhotoPath,
                        selected.otherUser.displayName,
                        Modifier.size(40.dp).clip(CircleShape)
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            selected.otherUser.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "Actualisation automatique",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconAction("more", "Sécurité", { safety = true })
                }
            }
            LazyColumn(
                Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 12.dp),
                state=listState,
                reverseLayout = true,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(state.messages[selected.id].orEmpty(), key = { it.id }) { message ->
                    val outgoing = message.senderId == state.api.session?.uid
                    val bubbleShape = RoundedCornerShape(
                        topStart = 12.dp,
                        topEnd = 12.dp,
                        bottomStart = if (outgoing) 12.dp else 4.dp,
                        bottomEnd = if (outgoing) 4.dp else 12.dp
                    )
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start
                    ) {
                        Text(
                            if (message.messageType == "TEXT") message.content else "Pièce jointe",
                            Modifier.widthIn(max = 320.dp)
                                .clip(bubbleShape)
                                .background(if (outgoing) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, bubbleShape)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            if (outgoing) {
                                if (message.readAt != null) "Lu · ${formatMessageTime(message.sentAt)}" else "Envoyé · ${formatMessageTime(message.sentAt)}"
                            } else {
                                formatMessageTime(message.sentAt)
                            },
                            Modifier.padding(top = 3.dp, start = 4.dp, end = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            state.failed[selected.id]?.let { pending ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (state.busy) "Envoi en cours…" else "Envoi non confirmé : ${pending.content.take(60)}",
                        Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                    TextButton({ state.send(selected.id, true) }, enabled = !state.busy) { Text("Réessayer") }
                }
            }
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        state.drafts[selected.id].orEmpty(),
                        { state.drafts[selected.id] = it.take(2000) },
                        Modifier.weight(1f),
                        placeholder = { Text("Votre message…") },
                        shape = RoundedCornerShape(10.dp),
                        maxLines = 4,
                        enabled = !state.busy
                    )
                    FilledIconButton(
                        { state.send(selected.id) },
                        Modifier.size(48.dp),
                        enabled = !state.busy && !state.drafts[selected.id].isNullOrBlank() && state.failed[selected.id] == null
                    ) { Glyph("send", MaterialTheme.colorScheme.onPrimary) }
                }
            }
        }
    }
    if (safety && selected != null) {
        LiveSafety(state, selected.otherUser.uid, selected.otherUser.displayName) { safety = false }
    }
}

@Composable
internal fun LiveSafety(state: LiveState, uid: String, name: String, dismiss: () -> Unit) {
    var action by remember { mutableStateOf<String?>(null) }
    var reason by remember { mutableStateOf("Comportement inapproprié") }
    var details by remember { mutableStateOf("") }
    AppDialog("Sécurité · $name", { if (!state.busy) dismiss() }) {
        Feedback(state)
        if (action == null) {
            OutlinedButton({ action = "report" }, Modifier.fillMaxWidth()) { Text("Signaler") }
            OutlinedButton({ action = "block" }, Modifier.fillMaxWidth()) { Text("Bloquer") }
            if (state.conversations.any { it.otherUser.uid == uid }) {
                OutlinedButton({ action = "unmatch" }, Modifier.fillMaxWidth()) { Text("Retirer la connexion") }
            }
        } else {
            if (action == "report") {
                OutlinedTextField(reason, { reason = it.take(100) }, Modifier.fillMaxWidth(), label = { Text("Motif") })
                OutlinedTextField(details, { details = it.take(if(state.api.isVibely) 390 else 1000) }, Modifier.fillMaxWidth(), label = { Text("Détails facultatifs") })
                Text("Votre signalement sera transmis pour examen.")
            } else {
                Text(if (action == "block") "Bloquer $name ? Vous ne pourrez plus échanger de messages."
                     else "Retirer votre connexion avec $name ? Vous perdrez tous les deux l’accès à la conversation.")
            }
            PrimaryButton("Confirmer", Modifier.fillMaxWidth(), enabled = !state.busy && reason.isNotBlank()) {
                state.safety(uid, action!!, reason, details, dismiss)
            }
            TextButton({ action = null }, Modifier.fillMaxWidth(), enabled = !state.busy) { Text("Annuler") }
        }
    }
}
