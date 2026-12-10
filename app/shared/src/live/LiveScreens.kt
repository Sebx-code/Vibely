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

val LocalTinderApi = staticCompositionLocalOf<TinderApi?> { null }

@Composable
internal fun LivePhoto(url: String?, name: String, modifier: Modifier = Modifier) {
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
        modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) {
            Image(image, "Photo de $name", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Glyph("Profile", modifier = Modifier.size(36.dp))
                val canRetry = url != null && (url.startsWith("https://") || url.startsWith("/api/photos/"))
                if (failed && canRetry) {
                    TextButton({ attempt++ }) { Text("Réessayer") }
                } else if (failed) {
                    Text("Sans photo", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                }
            }
        }
    }
}

@Composable
fun LiveDiscovery(state: LiveState, reducedMotion: Boolean = false) {
    var details by remember { mutableStateOf<DiscoveryProfile?>(null) }
    var safety by remember { mutableStateOf<UserResponse?>(null) }
    val candidate = state.profiles.firstOrNull()
    val nextCandidate = state.profiles.getOrNull(1)
    val scope = rememberCoroutineScope()

    LaunchedEffect(candidate == null, state.me?.isActive, state.category, state.recommendationQuery) {
        if (candidate == null && state.me?.isActive == true && state.category == null && state.recommendationQuery == null) {
            while (true) {
                kotlinx.coroutines.delay(30_000)
                state.refreshEmptyDiscovery()
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val height = (maxHeight - 132.dp).coerceIn(260.dp, 560.dp)
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            state.category?.let { category ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Filtre : $category",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(
                            { state.action { state.category = null; state.loadDiscovery() } },
                            enabled = !state.busy,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) { Text("Tout voir") }
                    }
                }
            }

            state.recommendationQuery?.let {query ->
                TextButton({state.action {state.recommendationQuery=null;state.loadDiscovery()}},enabled=!state.busy) {Text("Recherche : $query · Effacer")}
            }
            if (state.me?.isActive == false) {
                EmptyState(
                    "Votre profil est en pause",
                    "Pour découvrir des personnes, activez « Visible dans la découverte » dans votre profil.",
                    "Mon profil"
                ) { state.destination = Destination.Profile }
            } else if (candidate == null && state.busy) {
                // Loading skeleton card
                Box(
                    Modifier.fillMaxWidth().height(height)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(color = TinderColors.Primary)
                        Text("Recherche de profils…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else if (candidate == null) {
                when {
                    state.discoveryUnavailable -> EmptyState("Découverte indisponible", "Réessayez dans quelques instants.")
                    state.nextCursor != null -> EmptyState("Poursuivre la recherche", "Il reste des profils à vérifier.")
                    else -> EmptyState(
                        "Aucun nouveau profil pour le moment",
                        "Vous avez vu tous les profils disponibles pour cette sélection. Revenez découvrir les nouveaux inscrits."
                    )
                }
                ActionButton(
                    if (state.discoveryUnavailable) "Réessayer" else if (state.nextCursor != null) "Continuer la recherche" else "Actualiser",
                    Modifier.fillMaxWidth(),
                    enabled = !state.busy,
                    loading = state.busy
                ) { state.action { state.loadDiscovery(state.nextCursor != null) } }
                if (state.conversations.isNotEmpty()) TextButton({ state.destination = Destination.Messages }) { Text("Voir mes matchs") }
            } else {
                val user = candidate.user
                val photoIndex = (state.photos[user.uid] ?: 0).coerceIn(0,(user.photos.size-1).coerceAtLeast(0))
                val pictures = user.photos.sortedWith(compareByDescending<PhotoResponse> {it.isPrimary}.thenBy {it.displayOrder})
                val drag = remember(user.uid) { Animatable(0f) }
                var width by remember { mutableStateOf(400f) }
                val triggerSwipe: (String) -> Unit = { direction ->
                    if (!state.busy) {
                        scope.launch {
                            val targetX = when (direction) {
                                "DISLIKE" -> -width * 1.4f
                                "LIKE", "SUPER_LIKE" -> width * 1.4f
                                else -> 0f
                            }
                            if (targetX != 0f && !reducedMotion) {
                                drag.animateTo(targetX, tween(180))
                            }
                            state.swipe(candidate, direction)
                        }
                    }
                }

                Box(Modifier.fillMaxWidth().height(height)) {
                    // Stacked card behind the active card
                    if (nextCandidate != null) {
                        val nextUser = nextCandidate.user
                        val nextPics = nextUser.photos.sortedWith(compareByDescending<PhotoResponse> {it.isPrimary}.thenBy {it.displayOrder})
                        Box(
                            Modifier.fillMaxSize()
                                .padding(horizontal = 10.dp)
                                .offset(y = 8.dp)
                                .graphicsLayer {
                                    val progress = (abs(drag.value) / (width * 0.28f)).coerceIn(0f, 1f)
                                    val s = 0.96f + 0.04f * progress
                                    scaleX = s
                                    scaleY = s
                                }
                                .clip(RoundedCornerShape(12.dp))
                        ) {
                            LivePhoto(nextPics.firstOrNull()?.storagePath, nextUser.displayName, Modifier.fillMaxSize())
                            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.22f)))
                        }
                    } else {
                        Box(
                            Modifier.fillMaxSize()
                                .padding(horizontal = 12.dp)
                                .offset(y = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        )
                    }

                    // Active swipeable card
                    Box(
                        Modifier.fillMaxSize()
                            .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
                            .graphicsLayer {
                                translationX = drag.value
                                rotationZ = if (reducedMotion) 0f else (drag.value / width * 12f).coerceIn(-12f, 12f)
                            }
                            .pointerInput(user.uid, state.busy) {
                                if (!state.busy) {
                                    detectHorizontalDragGestures(
                                        onHorizontalDrag = { change, delta ->
                                            change.consume()
                                            scope.launch { drag.snapTo(drag.value + delta) }
                                        },
                                        onDragCancel = {
                                            scope.launch { drag.animateTo(0f, spring()) }
                                        },
                                        onDragEnd = {
                                            if (abs(drag.value) > width * 0.28f) {
                                                triggerSwipe(if (drag.value > 0) "LIKE" else "DISLIKE")
                                            } else {
                                                scope.launch { drag.animateTo(0f, spring()) }
                                            }
                                        }
                                    )
                                }
                            }
                    ) {
                        ProfileCard(
                            profile = candidate,
                            photo = photoIndex,
                            setPhoto = { state.photos[user.uid] = it },
                            details = { details = candidate },
                            image = {
                                LivePhoto(pictures.getOrNull(photoIndex)?.storagePath, user.displayName, Modifier.fillMaxSize())
                            }
                        )

                        if (user.isVerified) {
                            Box(Modifier.align(Alignment.TopEnd).padding(top = 24.dp, end = 14.dp)) {
                                VerifiedBadge(onPhoto = true)
                            }
                        }

                        val dragRatio = (abs(drag.value) / (width * 0.28f)).coerceIn(0f, 1f)
                        if (dragRatio > 0.08f) {
                            val isLike = drag.value > 0
                            val stampColor = if (isLike) TinderColors.Like else TinderColors.Pass
                            Text(
                                if (isLike) "LIKE" else "PASS",
                                modifier = Modifier
                                    .align(if (isLike) Alignment.TopStart else Alignment.TopEnd)
                                    .padding(top = 48.dp, start = 24.dp, end = 24.dp)
                                    .rotate(if (isLike) -14f else 14f)
                                    .alpha(dragRatio)
                                    .border(3.dp, stampColor, RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.92f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                color = stampColor,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                SwipeActionBar(
                    enabled = !state.busy,
                    swipe = { action ->
                        triggerSwipe(if (action == SwipeAction.PASS) "DISLIKE" else action.name)
                    }
                )
            }
        }
    }

    details?.let { item ->
        val user = item.user
        val orderedPhotos = user.photos.sortedWith(compareByDescending<PhotoResponse> {it.isPrimary}.thenBy {it.displayOrder})
        AppDialog("${user.displayName}, ${user.age}", { details = null }) {
            if (orderedPhotos.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    orderedPhotos.forEach { photo ->
                        LivePhoto(
                            photo.storagePath,
                            user.displayName,
                            Modifier.width(if (orderedPhotos.size == 1) 360.dp else 240.dp).height(280.dp)
                        )
                    }
                }
            } else {
                LivePhoto(null, user.displayName, Modifier.fillMaxWidth().height(220.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (user.isVerified) VerifiedBadge()
                item.distanceKm?.let { km -> Text("À $km km", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                user.gender?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Text(user.bio?.takeIf { it.isNotBlank() } ?: "Aucune biographie pour le moment.")
            if (user.interests.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    user.interests.forEach { Tag(it) }
                }
            }
            OutlinedButton({ details = null; safety = user }, Modifier.fillMaxWidth()) {
                Text("Signaler ou bloquer")
            }
        }
    }
    safety?.let { user -> LiveSafety(state, user.uid, user.displayName) { safety = null } }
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
                    if (search.isNotBlank()) "Essayez un autre prénom." else "Les conversations apparaissent après un match réciproque."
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
private fun LiveSafety(state: LiveState, uid: String, name: String, dismiss: () -> Unit) {
    var action by remember { mutableStateOf<String?>(null) }
    var reason by remember { mutableStateOf("Comportement inapproprié") }
    var details by remember { mutableStateOf("") }
    AppDialog("Sécurité · $name", { if (!state.busy) dismiss() }) {
        Feedback(state)
        if (action == null) {
            OutlinedButton({ action = "report" }, Modifier.fillMaxWidth()) { Text("Signaler") }
            OutlinedButton({ action = "block" }, Modifier.fillMaxWidth()) { Text("Bloquer") }
            if (state.conversations.any { it.otherUser.uid == uid }) {
                OutlinedButton({ action = "unmatch" }, Modifier.fillMaxWidth()) { Text("Retirer le match") }
            }
        } else {
            if (action == "report") {
                OutlinedTextField(reason, { reason = it.take(100) }, Modifier.fillMaxWidth(), label = { Text("Motif") })
                OutlinedTextField(details, { details = it.take(1000) }, Modifier.fillMaxWidth(), label = { Text("Détails facultatifs") })
                Text("Votre signalement sera transmis pour examen.")
            } else {
                Text(if (action == "block") "Bloquer $name ? Vous ne pourrez plus échanger de messages."
                     else "Retirer votre match avec $name ? Vous perdrez tous les deux l’accès à la conversation.")
            }
            PrimaryButton("Confirmer", Modifier.fillMaxWidth(), enabled = !state.busy && reason.isNotBlank()) {
                state.safety(uid, action!!, reason, details, dismiss)
            }
            TextButton({ action = null }, Modifier.fillMaxWidth(), enabled = !state.busy) { Text("Annuler") }
        }
    }
}
