package com.sebxcode.vibely.live

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import com.sebxcode.vibely.api.PostPhoto
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.blur
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sebxcode.vibely.api.CommunityPost
import com.sebxcode.vibely.ui.*
import kotlin.random.Random

private const val ReferencePrefix = "vibely:post:"
private val postIdPattern = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

internal fun sharedPostReference(id: String): String {
    require(postIdPattern.matches(id))
    return ReferencePrefix + id
}

internal fun sharedPostId(content: String?): String? =
    content?.takeIf { it.startsWith(ReferencePrefix) }?.removePrefix(ReferencePrefix)?.takeIf(postIdPattern::matches)

@Composable
internal fun SensitiveSwitch(checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    val label = t("Contenu sensible", "Sensitive content")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Text(t("Masquer ce post jusqu’à ce qu’on choisisse de le voir.",
                "Hide this post until someone chooses to see it."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        VSwitch(checked, change, Modifier.semantics { contentDescription = label }, enabled)
    }
}

@Composable
internal fun PostBody(state: LiveState, post: CommunityPost, actions: @Composable () -> Unit = {}) {
    var revealed by remember(post.id, post.sensitive) { mutableStateOf(!post.sensitive) }
    if (!revealed) {
        // Blur a neutral skeleton. Actual text, bitmap and accessibility labels stay out of composition.
        Box(Modifier.fillMaxWidth().clip(VibeShape.action).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center) {
            Column(Modifier.fillMaxWidth().blur(12.dp).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (width in listOf(.9f, .55f, .76f, .38f)) {
                    Spacer(Modifier.fillMaxWidth(width).height(16.dp).background(MaterialTheme.colorScheme.outlineVariant))
                }
            }
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(t("Contenu sensible", "Sensitive content"), style = MaterialTheme.typography.titleMedium)
                VTextButton({ revealed = true }) { Text(t("Afficher", "Show")) }
            }
        }
        return
    }
    if (post.sensitive) VTextButton({ revealed = false }) { Text(t("Masquer le contenu", "Hide content")) }
    if (post.text.isNotBlank()) Text(post.text, style = MaterialTheme.typography.bodyLarge)
    post.imagePath?.let { path ->
        val photos = listOf(PostPhoto(path,post.imageAlt)) + post.extraPhotos
        val pager = rememberPagerState { photos.size }
        val scope = rememberCoroutineScope()
        HorizontalPager(pager, Modifier.fillMaxWidth(), key = { photos[it].path }) { index ->
            val photo = photos[index]
            var load by remember(photo.path, state.saveData) { mutableStateOf(!state.saveData) }
            if (load) LivePhoto(photo.path, post.author, Modifier.fillMaxWidth().height(220.dp).clip(VibeShape.action),
                imageAlt = photo.alt)
            else VOutlinedButton({ load = true }) { Text(t("Charger la photo", "Load photo")) }
        }
        if (photos.size > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            VTextButton({ scope.launch { pager.scrollToPage(pager.currentPage-1) } }, enabled = pager.currentPage > 0) {
                Text(t("Précédente", "Previous"))
            }
            Text("${pager.currentPage + 1} / ${photos.size}")
            VTextButton({ scope.launch { pager.scrollToPage(pager.currentPage+1) } }, enabled = pager.currentPage < photos.lastIndex) {
                Text(t("Suivante", "Next"))
            }
        }
    }
    if (post.videoPath != null) key(post.id) {
        var requested by remember { mutableStateOf(false) }
        var video by remember { mutableStateOf<ByteArray?>(null) }
        var failed by remember { mutableStateOf(false) }
        if (!requested) {
            VOutlinedButton({ requested = true }) {
                Text(if (failed) t("Réessayer la vidéo", "Retry video") else t("Charger la vidéo", "Load video"))
            }
        } else {
            LaunchedEffect(post.id) {
                try { video = state.api.loadVideo(post.id) }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { failed = true; requested = false }
            }
            val clip = video
            if (clip == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else com.sebxcode.vibely.data.VideoPlayer(clip,Modifier.fillMaxWidth())
            VTextButton({ requested = false; video = null; failed = false }) {
                Text(t("Fermer la vidéo", "Close video"))
            }
        }
    }
    actions()
}

@Composable
internal fun PostComments(state: LiveState, postId: String) {
    var comments by remember(postId) { mutableStateOf<List<CommunityPost>?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(postId, attempt) {
        failed = false
        try { comments = state.api.comments(postId) }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    HorizontalDivider()
    Text(t("Commentaires", "Comments"), style = MaterialTheme.typography.titleMedium)
    if (failed) VTextButton({ attempt++ }) { Text(t("Réessayer", "Retry")) }
    else if (comments == null) LinearProgressIndicator(Modifier.fillMaxWidth())
    else if (comments.isNullOrEmpty()) Text(t("Pas encore de commentaire.", "No comments yet."))
    var reply by remember(postId) { mutableStateOf("") }
    var replying by remember(postId) { mutableStateOf<CommunityPost?>(null) }
    var mentioning by remember(postId) { mutableStateOf<CommunityPost?>(null) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    if (state.canParticipate) {
        (replying ?: mentioning)?.let { target ->
            Text(if (replying != null) t("En réponse à ", "Replying to ") + target.author else "@${target.author}",
                color = MaterialTheme.colorScheme.primary)
            if (replying != null) Text(target.text, maxLines = 2, style = MaterialTheme.typography.bodySmall)
            VTextButton({ replying = null; mentioning = null }, enabled = !state.busy) { Text(t("Annuler", "Cancel")) }
        }
        VField(reply, { if (it.length <= 500) reply = it }, Modifier.fillMaxWidth().focusRequester(focus),
            label = { Text(t("Ton commentaire", "Your comment")) }, enabled = !state.busy)
        VTextButton(enabled = reply.isNotBlank() && !state.busy && comments != null, onClick = {
            state.action {
                state.api.comment(postId, reply.trim(),replying?.id,mentioning?.id)
                replying = null
                mentioning = null
                reply = ""
                attempt++
            }
        }) { Text(t("Envoyer", "Send")) }
    } else {
        VTextButton(onClick = { state.showVerification = true }) { Text(t("Ajouter un commentaire", "Add a comment")) }
    }
    comments.orEmpty().forEach { comment ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InitialAvatar(comment.author, 32.dp)
            Column(Modifier.weight(1f)) {
                Text(comment.author, style = MaterialTheme.typography.titleMedium)
                comment.target?.let { target ->
                    val quote = target.quote
                    Text(if (quote == null) "@${target.author}" else "↳ ${target.author} · $quote",
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                }
                Text(comment.text)
                if (state.canParticipate) Row {
                    VTextButton({
                        replying = comment; mentioning = null; focus.requestFocus()
                    }, enabled = !state.busy) { Text(t("Répondre", "Reply")) }
                    VTextButton({
                        mentioning = comment; replying = null; focus.requestFocus()
                    }, enabled = !state.busy) { Text(t("@ Mentionner", "@ Mention")) }
                }
            }
        }
    }
}

@Composable
internal fun SharePost(state: LiveState, postId: String, close: () -> Unit) {
    var recipient by remember { mutableStateOf<String?>(null) }
    val clientId = remember(recipient, postId) { "share-" + Random.nextLong().toULong() }
    val chosen = state.conversations.firstOrNull { it.id == recipient }
    PostSheet(close, state.busy) {
        Text(t("Partager en privé", "Share privately"), style = MaterialTheme.typography.titleLarge)
        if (state.conversations.isEmpty()) {
            Text(t("Ajoute un ami dans Explorer pour lui envoyer une publication.",
                "Add a friend in Explore to share a post with them."))
        } else {
            Text(t("Seules les personnes qui ont accès à la publication pourront l’ouvrir.",
                "Only people with access to the post will be able to open it."))
            state.conversations.forEach { chat ->
                val current = chat.id == recipient
                VTextButton({ recipient = chat.id }, Modifier.fillMaxWidth().semantics { selected = current },
                    enabled = !state.busy) {
                    InitialAvatar(chat.otherUser.displayName, 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(chat.otherUser.displayName, Modifier.weight(1f))
                    if (current) Glyph("check", MaterialTheme.vibe.link)
                }
            }
            state.error?.let { Notice(it, Tone.Error) }
            VButton(onClick = {
                if (chosen != null) state.action {
                    state.sharePost(postId, chosen.id, clientId)
                    close()
                }
            }, modifier = Modifier.fillMaxWidth(), enabled = chosen != null && !state.busy) {
                Text(t("Envoyer", "Send"))
            }
        }
    }
}

@Composable
internal fun SharedPostLink(state: LiveState, postId: String) {
    var opened by remember(postId) { mutableStateOf<CommunityPost?>(null) }
    VOutlinedButton(enabled = !state.busy, onClick = {
        state.action { opened = state.api.getPost(postId) }
    }) {
        Glyph("share", LocalContentColor.current)
        Spacer(Modifier.width(8.dp))
        Text(t("Voir la publication", "View post"))
    }
    opened?.let { post ->
        PostSheet({ opened = null }, false) {
            Text(post.author, style = MaterialTheme.typography.titleLarge)
            Text(postTime(post.publishedAt), color = MaterialTheme.colorScheme.onSurfaceVariant)
            PostBody(state, post)
        }
    }
}

@Composable
internal fun PostSheet(close: () -> Unit, busy: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val reduced = LocalReducedMotion.current
    val progress = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(closing, reduced) {
        progress.animateTo(if (closing) 0f else 1f, tween(if (reduced) QuickFade else 300,
            easing = if (closing) FastOutLinearInEasing else EnterEasing))
        if (closing) close()
    }
    Dialog(onDismissRequest = { if (!busy) closing = true },
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Spacer(Modifier.matchParentSize().clickable(enabled = !busy, onClick = { closing = true })
                .clearAndSetSemantics { })
            Surface(Modifier.widthIn(max = 600.dp).fillMaxWidth().graphicsLayer {
                alpha = progress.value
                if (!reduced) translationY = size.height * (1f - progress.value)
            }, shape = VibeShape.sheet) {
                Column(Modifier.navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.fillMaxWidth().pointerInput(busy) {
                        var distance = 0f
                        detectVerticalDragGestures(
                            onDragStart = { distance = 0f },
                            onDragEnd = { if (!busy && distance > 48.dp.toPx()) closing = true }
                        ) { _, delta -> distance += delta }
                    }, contentAlignment = Alignment.Center) {
                        Spacer(Modifier.size(32.dp, 4.dp).background(MaterialTheme.colorScheme.outline, CircleShape))
                        VTextButton({ closing = true }, Modifier.align(Alignment.CenterEnd), enabled = !busy) {
                            Text(t("Fermer", "Close"))
                        }
                    }
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
                }
            }
        }
    }
}
