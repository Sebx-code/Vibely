package com.sebxcode.vibely.live

import androidx.compose.foundation.*
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import com.sebxcode.vibely.ui.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sebxcode.vibely.api.CommunityPost
import com.sebxcode.vibely.api.CircleDto
import com.sebxcode.vibely.api.CircleMember
import com.sebxcode.vibely.data.ApiFailure
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import com.sebxcode.vibely.data.PickedPhoto
import com.sebxcode.vibely.data.rememberPhotoPicker

@Composable
internal fun CommunityFeed(state: LiveState) {
    val savedOnly = state.viewingSaved
    DisposableEffect(state) { onDispose { state.viewingSaved = false } }
    val posts = if (savedOnly) state.savedPosts else state.feed
    var hasMore by remember(savedOnly) { mutableStateOf(true) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Surface(shape = VibeShape.banner, color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(t("VIBELY / LE FIL", "VIBELY / FEED"), style = MaterialTheme.eyebrow, color = MaterialTheme.vibe.link)
                    Text(t("Ça dit quoi ?", "What’s up?"), style = MaterialTheme.typography.headlineMedium)
                    Text(t("Les délires du jour, les bons plans et les sorties qui se préparent.", "Today’s stories, good finds and plans in the making."))
                    VTextButton(onClick = { state.navigateTo(com.sebxcode.vibely.ui.Destination.Create) }) {
                        Text(if (state.verification?.status == com.sebxcode.vibely.api.VerificationStatus.PENDING)
                            t("Suivre ma vérification", "Check my status") else t("Publier sur le fil →", "Post to the feed →"))
                    }
                }
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.Center) {
                VFilterChip(!savedOnly, { state.viewingSaved = false }, enabled = !state.busy, label = { Text(t("Derniers posts", "Latest posts")) })
                if (state.api.isVibely) VFilterChip(savedOnly, {
                    if (!state.canParticipate) state.showVerification = true
                    else state.action {
                        state.loadBookmarks()
                        if (state.destination == Destination.Feed) state.viewingSaved = true
                    }
                }, label = { Text(t("Favoris", "Saved")) }, leadingIcon = {
                    Glyph("bookmark", LocalContentColor.current, Modifier.size(18.dp), filled = savedOnly)
                }, enabled = !state.busy)
            }
        }
        if (posts.isEmpty() && state.busy) item { FeedSkeleton() }
        else if (posts.isEmpty()) item { Text(when {
            savedOnly -> t("Enregistre une publication pour la retrouver ici.", "Save a post to find it here.")
            state.canParticipate -> t("Le fil est calme. Tu lances la discussion ?", "It’s quiet in here. Want to start the conversation?")
            else -> t("Pas encore de publication. Repasse un peu plus tard !", "No posts yet. Check back soon!")
        }) }
        items(posts, key = { it.id }) { post ->
            Box(Modifier.postArrival(!savedOnly && state.arrivingPostId == post.id) { state.arrivingPostId = null }) {
                PostCard(state, post)
            }
        }
        val canLoadMore = if (savedOnly) state.moreSaved else hasMore && posts.size >= 20
        if (state.api.isVibely && posts.isNotEmpty() && canLoadMore) item {
            VTextButton(enabled = !state.busy, onClick = { state.action {
                if (savedOnly) state.loadBookmarks(append = true)
                else {
                    val page = state.api.feed(posts.last().id)
                    state.feed = (posts + page).distinctBy { it.id }
                    hasMore = page.size >= 20 && state.feed.size > posts.size
                }
            } }) { Text(t("Charger plus de publications", "Load more posts")) }
        }
    }
}

@Composable
private fun PostCard(state: LiveState, post: CommunityPost) {
    var showComments by remember(post.id) { mutableStateOf(false) }
    var sharing by remember(post.id) { mutableStateOf(false) }
    var reporting by remember(post.id) { mutableStateOf(false) }
    var reason by remember(post.id) { mutableStateOf("") }
    val en = LocalEnglish.current
    val haptic = LocalHapticFeedback.current
    var reactionEvent by remember(post.id) { mutableIntStateOf(0) }
    Surface(shape = VibeShape.card, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                InitialAvatar(post.author, 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(post.author, style = MaterialTheme.typography.titleMedium)
                    Text(postTime(post.publishedAt), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconAction("flag", t("Signaler cette publication", "Report post"), { reporting = true })
            }
            PostBody(state, post) {
                if (state.api.isVibely) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val reaction = if (post.reacted) t("Retirer mon like", "Unlike") else t("J’aime", "Like")
                        VTextButton(enabled = !state.busy, modifier = Modifier.semantics {
                            contentDescription = reaction
                            selected = post.reacted
                        }, onClick = {
                            if (state.canParticipate) {
                                state.action {
                                    state.reactTo(post)
                                    reactionEvent++
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            } else state.showVerification = true
                        }) {
                            Glyph("heart", LocalContentColor.current, Modifier.size(24.dp).reactionMotion(reactionEvent), filled = post.reacted)
                            Spacer(Modifier.width(8.dp))
                            Text(post.reactions.toString())
                        }
                        val commentLabel = if (showComments) t("Masquer les commentaires", "Hide comments") else t("Commentaires", "Comments")
                        IconButton(enabled = !state.busy, onClick = {
                            showComments = !showComments
                        }, modifier = Modifier.semantics { contentDescription = commentLabel }) {
                            Glyph("Messages", MaterialTheme.vibe.link, filled = showComments)
                        }
                        val shareLabel = t("Partager en privé", "Share privately")
                        IconButton(enabled = !state.busy, onClick = {
                            if (!state.canParticipate) state.showVerification = true
                            else state.action {
                                state.conversations = state.api.conversations()
                                sharing = true
                            }
                        }, modifier = Modifier.semantics { contentDescription = shareLabel }) {
                            Glyph("share", MaterialTheme.vibe.link)
                        }
                        val saveLabel = if (post.saved) t("Retirer des favoris", "Remove from saved") else t("Enregistrer", "Save")
                        IconButton(enabled = !state.busy, onClick = {
                            if (!state.canParticipate) state.showVerification = true
                            else state.action { state.changeBookmark(post) }
                        }, modifier = Modifier.semantics { contentDescription = saveLabel; selected = post.saved }) {
                            Glyph("bookmark", MaterialTheme.vibe.link, filled = post.saved)
                        }
                    }
                    if (showComments) PostComments(state, post.id)
                }
            }
        }
    }
    if (sharing) SharePost(state, post.id) { sharing = false }
    if (reporting) {
        fun submitReport(detail: String) {
            state.action {
                state.api.reportPost(post.id, detail)
                reporting = false
                reason = ""
                state.notice = if (en) "Thanks. Your report was sent." else "Merci. Ton signalement a été transmis."
            }
        }
        AlertDialog(
            onDismissRequest = { if (!state.busy) reporting = false },
            title = { Text(t("Signaler cette publication", "Report post")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(t("Choisis un motif pour envoyer le signalement ou écris le tien.",
                        "Select a reason to send your report or write your own."))
                    listOf(t("Harcèlement", "Harassment"), t("Spam", "Spam"),
                        t("Contenu dangereux", "Harmful content")).forEach { label ->
                        VOutlinedButton({ submitReport(label) }, Modifier.fillMaxWidth(), enabled = !state.busy) {
                            Text(label)
                        }
                    }
                    VField(reason, { reason = it.take(500) }, enabled = !state.busy,
                        label = { Text(t("Autre motif", "Other reason")) })
                    state.error?.let { Notice(it, Tone.Error) }
                }
            },
            dismissButton = { VTextButton({ reporting = false }, enabled = !state.busy) { Text(t("Annuler", "Cancel")) } },
            confirmButton = {
                VTextButton({ submitReport(reason.trim()) }, enabled = reason.isNotBlank() && !state.busy) {
                    Text(t("Envoyer", "Send"))
                }
            }
        )
    }
}

@Composable
internal fun CreatePost(state: LiveState) {
    val en = LocalEnglish.current
    val haptic = LocalHapticFeedback.current
    var draft by remember { mutableStateOf("") }
    val photos = remember { mutableStateListOf<Pair<PickedPhoto,String>>() }
    var video by remember { mutableStateOf<ByteArray?>(null) }
    val chooseVideo = com.sebxcode.vibely.data.rememberVideoPicker { bytes ->
        if (bytes != null && photos.isEmpty()) video = bytes
    }
    var sensitive by remember { mutableStateOf(false) }
    val picker = rememberPhotoPicker({ picked ->
        if (picked != null && photos.size < 4) {
            if (photos.sumOf { it.first.bytes.size } + picked.bytes.size > com.sebxcode.vibely.api.MAX_ALBUM_BYTES)
                state.error = if (en) "Choose up to 12 MB of photos." else "Choisis au maximum 12 Mo de photos."
            else photos.add(picked to "")
        }
    }, { state.error = it })
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(t("Tu racontes quoi ?", "What’s on your mind?"), style = MaterialTheme.typography.headlineMedium)
        Text(t("Tout le monde sur Vibely peut lire ce post, même sans vérification. Pour rester entre potes, publie dans un cercle privé.", "Anyone on Vibely can read this, even before verification. To keep it between friends, post in a private circle."), color = MaterialTheme.colorScheme.onSurfaceVariant)
        VField(draft, { if (it.length <= 500) draft = it }, Modifier.fillMaxWidth().heightIn(min = 150.dp), label = { Text(t("Ton post", "Your post")) }, supportingText = { Text("${draft.length}/500") }, enabled = !state.busy)
        if (state.api.isVibely) {
            photos.forEachIndexed { index, (photo, alt) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${index+1}. ${photo.fileName}", Modifier.weight(1f), maxLines = 2)
                    VTextButton({ photos.removeAt(index) }, enabled = !state.busy) { Text(t("Retirer", "Remove")) }
                }
                VField(alt, { value -> if (value.length <= 300) photos[index] = photo to value },
                    Modifier.fillMaxWidth(), label = { Text(t("Description de la photo", "Photo description") + " ${index+1}") },
                    supportingText = { Text(t("Pour les lecteurs d’écran", "For screen readers") + " · ${alt.length}/300") },
                    enabled = !state.busy)
            }
            if (photos.size < 4 && video == null) VOutlinedButton(onClick = picker, enabled = !state.busy) {
                Text(t("Ajouter une photo", "Add photo") + " · ${photos.size}/4")
            }
            if (photos.isEmpty()) {
                val clip = video
                if (clip == null) VOutlinedButton(chooseVideo, enabled = !state.busy) {
                    Text(t("Ajouter une vidéo MP4 · 10 Mo max.", "Add MP4 video · up to 10 MB"))
                } else {
                    com.sebxcode.vibely.data.VideoPlayer(clip,Modifier.fillMaxWidth())
                    VTextButton({ video = null }, enabled = !state.busy) { Text(t("Retirer la vidéo", "Remove video")) }
                }
            }
            SensitiveSwitch(sensitive, !state.busy) { sensitive = it }
        }
        VButton(enabled = (draft.isNotBlank() || photos.isNotEmpty() || video != null) && !state.busy, onClick = { state.action {
            val post = video?.let { state.api.publishVideo(draft.trim(),it,sensitive) } ?: when (photos.size) {
                0 -> state.api.publish(draft.trim(), sensitive)
                1 -> state.api.publishPhoto(draft.trim(), photos.first().first, photos.first().second, sensitive)
                else -> state.api.publishAlbum(draft.trim(), photos.toList(), sensitive)
            }
            state.arrivingPostId = post.id
            state.feed = listOf(post) + state.feed
            draft = ""
            photos.clear()
            video = null
            state.destination = Destination.Feed
            state.notice = if (en) "It’s live." else "C’est publié."
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        } }) { Text(t("Publier", "Post")) }
    }
}

@Composable
internal fun VibelyExplore(state: LiveState) {
    val en = LocalEnglish.current
    var safety by remember { mutableStateOf<com.sebxcode.vibely.api.UserResponse?>(null) }
    safety?.let { person -> LiveSafety(state,person.uid,person.displayName) { safety = null } }
    var requests by remember { mutableStateOf<List<com.sebxcode.vibely.api.UserResponse>>(emptyList()) }
    var requested by remember { mutableStateOf(setOf<String>()) }
    val exploreList = rememberLazyListState()
    val target = state.noticeTarget?.takeIf { it.kind == "FRIEND" }?.targetId
    DisposableEffect(Unit) {
        onDispose { if (state.noticeTarget?.kind == "FRIEND") state.noticeTarget = null }
    }
    LaunchedEffect(state.api.isVibely, target) {
        if (state.api.isVibely) state.action {
            requests = state.api.friendRequests().sortedByDescending { it.uid == target }
            if (target != null) exploreList.scrollToItem(0)
        }
    }
    LazyColumn(state = exploreList, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(t("De nouvelles têtes", "New faces"), style = MaterialTheme.typography.headlineMedium); Text(t("Qui partage tes délires ?", "Who’s into the same things?")) }
        if (requests.isNotEmpty()) item { Text(t("Demandes d’amitié", "Friend requests"), style = MaterialTheme.typography.titleLarge) }
        items(requests, key = { "request-${it.uid}" }) { user ->
            Surface(shape = VibeShape.card, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(user.displayName, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    VTextButton(enabled = !state.busy, onClick = { state.action { state.api.acceptFriend(user.uid)
                        state.inbox.remove("FRIEND", user.uid)
                        requests = requests.filterNot { it.uid == user.uid }
                        state.conversations = state.api.conversations()
                        state.notice = if (en) "You can now chat with ${user.displayName}." else "Tu peux maintenant discuter avec ${user.displayName}." } }) { Text(t("Accepter", "Accept")) }
                }
            }
        }
        if (state.profiles.isEmpty()) item { Text(if (state.discoveryUnavailable) t("Impossible de charger les profils. Appuie sur Actualiser.", "Couldn’t load profiles. Tap Refresh to try again.") else t("Aucun profil à découvrir pour le moment.", "No profiles to discover yet.")) }
        items(state.profiles, key = { it.user.uid }) { profile ->
            val user = profile.user
            Surface(shape = VibeShape.card, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LivePhoto(if (state.saveData) null else (user.photos.firstOrNull { it.isPrimary }?.storagePath ?: user.photos.firstOrNull()?.storagePath), user.displayName, Modifier.size(56.dp).clip(CircleShape), avatarSize = 56.dp)
                        Column(Modifier.weight(1f)) { Text(user.displayName, style = MaterialTheme.typography.titleMedium); if (user.isVerified) Text(t("Âge vérifié", "Age verified"), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall) }
                    }
                    VTextButton(onClick = { safety = user }) { Text(t("Signaler ou bloquer", "Report or block")) }
                    user.bio?.let { Text(it) }
                    if (user.interests.isNotEmpty()) Text(user.interests.joinToString(" · ") { if (en) defaultInterestCatalog[it] ?: it else it }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (state.api.isVibely) VOutlinedButton(enabled = !state.busy && user.uid !in requested, onClick = { state.action { state.api.requestFriend(user.uid); requested = requested + user.uid } }) { Text(if (user.uid in requested) t("Demande envoyée", "Request sent") else t("Ajouter en ami", "Add friend")) }
                }
            }
        }
        if (state.nextCursor != null) item { VTextButton(enabled = !state.busy, onClick = { state.action { state.loadDiscovery(true) } }) { Text(t("Voir plus", "See more")) } }
    }
}

@Composable
internal fun CirclesScreen(state: LiveState) {
    val en = LocalEnglish.current
    val haptic = LocalHapticFeedback.current
    var joinedId by remember { mutableStateOf<String?>(null) }
    var arrivingId by remember { mutableStateOf<String?>(null) }
    val circleList = rememberLazyListState()
    var circles by remember { mutableStateOf<List<CircleDto>>(emptyList()) }
    var selected by remember { mutableStateOf<CircleDto?>(null) }
    var roster by remember(selected?.id) { mutableStateOf<List<CircleMember>?>(null) }
    var decision by remember { mutableStateOf<CircleDecision?>(null) }
    val me = state.me?.uid.orEmpty()
    var sensitive by remember(selected?.id) { mutableStateOf(false) }
    var posts by remember { mutableStateOf<List<CommunityPost>>(emptyList()) }
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var draft by remember(selected?.id) { mutableStateOf("") }
    var invite by remember(selected?.id) { mutableStateOf("") }
    val target = state.noticeTarget?.takeIf { it.kind == "CIRCLE" }?.targetId
    DisposableEffect(Unit) {
        onDispose { if (state.noticeTarget?.kind == "CIRCLE") state.noticeTarget = null }
    }
    LaunchedEffect(state.api.isVibely, target) {
        if (state.api.isVibely) state.action {
            circles = state.api.circles().sortedByDescending { it.id == target }
            if (target != null) {
                selected = null
                circleList.scrollToItem(0)
            }
        }
    }
    fun closeCircle(id: String) {
        posts = emptyList()
        roster = null
        selected = null
        decision = null
        arrivingId = null
        circles = circles.filterNot { it.id == id }
        state.inbox.remove("CIRCLE",id)
    }
    suspend fun refreshRoster(circle: CircleDto) {
        val people = state.api.circleMembers(circle.id)
        val mine = people.firstOrNull { it.uid == me }
        if (mine == null) {
            closeCircle(circle.id)
            return
        }
        selected = circle.copy(role = mine.role)
        circles = circles.map { if (it.id == circle.id) it.copy(role = mine.role) else it }
        roster = people
    }
    // A revocation or role change by someone else invalidates the open private view.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(selected?.id,lifecycle) {
        val id = selected?.id ?: return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                if (!state.busy) {
                    try {
                        val latest = state.api.circles()
                        if (!state.busy && selected?.id == id) {
                            circles = latest
                            val current = latest.firstOrNull { it.id == id && it.role != "INVITED" }
                            if (current == null) {
                                closeCircle(id)
                                state.error = state.api.copy("Tu n’as plus accès à ce cercle.", "You no longer have access to this circle.")
                                return@repeatOnLifecycle
                            }
                            if (selected?.role != current.role) {
                                selected = current
                                decision = null
                                roster = null
                            }
                        }
                    } catch (e: CancellationException) { throw e }
                    catch (e: ApiFailure) {
                        if (e.status in 401..403 && selected?.id == id) closeCircle(id)
                    } catch (_: Exception) { /* Retry on the next foreground refresh. */ }
                }
                delay(if (state.saveData) 90_000L else 30_000L)
            }
        }
    }
    decision?.let { choice ->
        CircleConfirmation(choice, dismiss = { decision = null }) {
            decision = null
            state.action {
                val id = choice.circle.id
                val user = choice.person?.uid
                when (choice.action) {
                    CircleAction.DECLINE -> state.api.declineCircle(id)
                    CircleAction.LEAVE -> state.api.leaveCircle(id)
                    CircleAction.REMOVE, CircleAction.CANCEL ->
                        state.api.removeFromCircle(id,requireNotNull(user),choice.action == CircleAction.CANCEL)
                    CircleAction.PROMOTE -> state.api.changeCircleRole(id,requireNotNull(user),"ADMIN")
                    CircleAction.DEMOTE -> state.api.changeCircleRole(id,requireNotNull(user),"MEMBER")
                    CircleAction.TRANSFER -> state.api.changeCircleRole(id,requireNotNull(user),"OWNER")
                }
                if (user == null) closeCircle(id)
                else {
                    roster = null
                    if (choice.action == CircleAction.TRANSFER) selected = choice.circle.copy(role = "ADMIN")
                    refreshRoster(choice.circle)
                }
                state.notice = state.api.copy("Cercle mis à jour.", "Circle updated.")
            }
        }
    }
    LaunchedEffect(selected?.id) { circleList.scrollToItem(0) }
    LaunchedEffect(arrivingId) { if (arrivingId != null) circleList.scrollToItem(2) }
    val opened = selected
    val members = roster
    if (opened != null && members != null) {
        CircleRoster(opened, members, me, state.busy, back = { roster = null },
            refresh = { state.action { refreshRoster(opened) } },
            choose = { action, person -> decision = CircleDecision(opened,action,person) })
        return
    }
    LazyColumn(state = circleList, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(t("Tes cercles", "Your circles"), style = MaterialTheme.typography.headlineMedium); Text(t("Pour les délires entre potes. Seuls les membres peuvent lire le fil du cercle.", "Just for friends. Only members can read the circle feed.")) }
        if (!state.api.isVibely) item { Text(t("Les cercles nécessitent le nouveau service Vibely.", "Circles require the new Vibely service.")) }
        else if (selected == null) {
            item {
                VField(name, { if (it.length <= 64) name = it }, Modifier.fillMaxWidth(), label = { Text(t("Nom du cercle", "Circle name")) })
                VField(description, { if (it.length <= 300) description = it }, Modifier.fillMaxWidth(), label = { Text(t("Description", "Description")) })
                VButton(enabled = name.trim().length >= 2 && !state.busy, onClick = { state.action { state.api.createCircle(name.trim(), description.trim()); circles = state.api.circles(); name = ""; description = "" } }) { Text(t("Créer un cercle", "Create a circle")) }
            }
            if (circles.isEmpty()) item { Text(t("Crée un cercle et invite tes potes.", "Create a circle and invite your friends.")) }
            items(circles, key = { it.id }) { circle ->
                Surface(Modifier.circleCelebration(joinedId == circle.id) { joinedId = null }, shape = VibeShape.card, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrivateCircleHeader(circle)
                        Text(circleRoleName(circle.role), style = MaterialTheme.typography.labelMedium)
                        if (circle.role == "INVITED") {
                            VButton(enabled = !state.busy, onClick = { state.action {
                                state.api.acceptCircle(circle.id)
                                state.inbox.remove("CIRCLE", circle.id)
                                circles = circles.map { if (it.id == circle.id) it.copy(role = "MEMBER") else it }
                                joinedId = circle.id
                            } }) { Text(t("Accepter l’invitation", "Accept invitation")) }
                            VTextButton({ decision = CircleDecision(circle,CircleAction.DECLINE) }, enabled = !state.busy, destructive = true) {
                                Text(t("Refuser l’invitation", "Decline invitation"))
                            }
                        } else VTextButton(enabled = !state.busy, onClick = { state.action {
                            posts = state.api.circleFeed(circle.id)
                            selected = circle
                        } }) { Text(t("Ouvrir", "Open")) }
                    }
                }
            }
        } else {
            val circle = selected!!
            item {
                VTextButton({ selected = null; arrivingId = null }, enabled = !state.busy) { Text(t("← Tous les cercles", "← All circles")) }; PrivateCircleHeader(circle)
                VOutlinedButton({ state.action { refreshRoster(circle) } }, enabled = !state.busy) {
                    Text(t("Membres", "Members"))
                }
                Text(t("Seuls les membres du cercle voient ce que tu publies ici.", "Only members of this circle can see what you post here."),
                    style = MaterialTheme.typography.bodyMedium)
                VField(draft, { if (it.length <= 500) draft = it }, Modifier.fillMaxWidth(), label = { Text(t("Écrire au cercle", "Write to the circle")) })
                SensitiveSwitch(sensitive, !state.busy) { sensitive = it }
                VButton(enabled = draft.isNotBlank() && !state.busy, onClick = { state.action {
                    val post = state.api.publishInCircle(circle.id, draft.trim(), sensitive)
                    sensitive = false
                    arrivingId = post.id
                    posts = listOf(post) + posts
                    draft = ""
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                } }) { Text(t("Publier", "Post")) }
                if (circle.role == "OWNER" || circle.role == "ADMIN") {
                    val people = (state.conversations.map { it.otherUser.uid to it.otherUser.displayName } +
                        state.profiles.map { it.user.uid to it.user.displayName }).distinctBy { it.first }
                    var expanded by remember(circle.id) { mutableStateOf(false) }
                    val sent = remember(circle.id) { mutableStateListOf<String>() }
                    VField(invite, { invite = it; expanded = true }, Modifier.fillMaxWidth(),
                        label = { Text(t("Inviter par nom", "Invite by name")) }, singleLine = true)
                    VTextButton({ expanded = !expanded }) { Text(if (expanded) t("Fermer la liste", "Close list") else t("Choisir quelqu’un", "Choose someone")) }
                    if (expanded) {
                        val candidates = people.filter { it.second.contains(invite.trim(), ignoreCase=true) && it.first !in sent }.take(8)
                        if (candidates.isEmpty()) Text(t("Aucun résultat dans tes contacts ou dans Explorer.", "No one found in your contacts or Explore."))
                        candidates.forEach { (uid, label) ->
                            VTextButton(enabled = !state.busy, onClick = { state.action {
                                state.api.invite(circle.id, uid)
                                sent.add(uid)
                                invite = ""
                                expanded = false
                                state.notice = if (en) "Invitation sent to $label." else "Invitation envoyée à $label."
                            } }) { Text(t("Inviter $label", "Invite $label")) }
                        }
                    }
                }
            }
            if (posts.isEmpty()) item { Text(t("Aucune publication dans ce cercle.", "No posts in this circle yet.")) }
            items(posts, key = { it.id }) { post -> Surface(Modifier.postArrival(arrivingId == post.id) { arrivingId = null }, shape = VibeShape.card, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) { Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    InitialAvatar(post.author, 40.dp)
                    Text(post.author, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text(postTime(post.publishedAt), style = MaterialTheme.typography.bodyMedium)
                }
                PostBody(state, post)
            } } }
        }
    }
}

// Community timestamps are epoch milliseconds. Cameroon uses UTC+1 throughout the year.
internal fun postTime(millis: Long): String =
    kotlin.time.Instant.fromEpochMilliseconds(millis + 3_600_000L).toString().substringAfter('T').take(5)

@Composable
private fun PrivateCircleHeader(circle: CircleDto) {
    val v = MaterialTheme.vibe
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        InitialAvatar(circle.name, 56.dp)
        Column(Modifier.weight(1f)) {
            Text(circle.name, style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Glyph("lock", v.link, Modifier.size(20.dp))
                Text(t("Privé", "Private"), color = v.link, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    if (circle.description.isNotBlank()) Text(circle.description)
}

@Composable
private fun FeedSkeleton() {
    val description = t("Chargement des publications…", "Loading posts…")
    val c = MaterialTheme.colorScheme
    val opacity = if (LocalReducedMotion.current) 1f else {
        val pulse = rememberInfiniteTransition(label = "feed")
        pulse.animateFloat(.55f, 1f, infiniteRepeatable(tween(1200), RepeatMode.Reverse),
            label = "placeholder").value
    }
    Surface(Modifier.fillMaxWidth().semantics { contentDescription = description },
        shape = VibeShape.card, border = BorderStroke(1.dp, c.outlineVariant), color = c.surface) {
        Column(Modifier.padding(16.dp).graphicsLayer { alpha = opacity },
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Spacer(Modifier.size(40.dp).background(c.surfaceVariant, CircleShape))
                Spacer(Modifier.width(128.dp).height(18.dp).background(c.surfaceVariant, VibeShape.field))
            }
            Spacer(Modifier.fillMaxWidth().height(16.dp).background(c.surfaceVariant, VibeShape.field))
            Spacer(Modifier.fillMaxWidth(.7f).height(16.dp).background(c.surfaceVariant, VibeShape.field))
        }
    }
}
