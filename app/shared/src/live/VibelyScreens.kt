package org.example.tinder.live

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.example.tinder.api.CommunityPost
import org.example.tinder.api.CircleDto
import org.example.tinder.data.PickedPhoto
import org.example.tinder.data.rememberPhotoPicker

@Composable
internal fun CommunityFeed(state: LiveState) {
    var hasMore by remember { mutableStateOf(true) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your campus. Your people. Your vibe.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text("La vie du campus, ensemble.", style = MaterialTheme.typography.headlineMedium)
                    Text("Des idées, des nouvelles et des conversations à partager.")
                    TextButton(onClick = { state.destination = org.example.tinder.ui.Destination.Create }) { Text("Créer une publication →") }
                }
            }
        }
        item { Text("À la une", style = MaterialTheme.typography.titleLarge) }
        if (state.feed.isEmpty()) item { Text(if (state.busy) "Chargement des publications…" else "Pas encore de publication. Lancez la conversation !") }
        items(state.feed, key = { it.id }) { post -> PostCard(state, post) }
        if (state.api.isVibely && state.feed.size >= 20 && hasMore) item {
            TextButton(enabled = !state.busy, onClick = { state.action {
                val page = state.api.feed(state.feed.last().id)
                val existing = state.feed.map { it.id }.toSet()
                val fresh = page.filterNot { it.id in existing }
                state.feed = state.feed + fresh
                hasMore = fresh.size >= 20
            } }) { Text("Charger plus de publications") }
        }
    }
}

@Composable
private fun PostCard(state: LiveState, post: CommunityPost) {
    var showComments by remember(post.id) { mutableStateOf(false) }
    var comments by remember(post.id) { mutableStateOf<List<CommunityPost>>(emptyList()) }
    var reply by remember(post.id) { mutableStateOf("") }
    var reporting by remember(post.id) { mutableStateOf(false) }
    var reason by remember(post.id) { mutableStateOf("") }
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(40.dp)) {
                    Box(contentAlignment = Alignment.Center) { Text(post.author.take(1).uppercase(), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
                }
                Text(post.author, style = MaterialTheme.typography.titleMedium)
            }
            if (post.text.isNotBlank()) Text(post.text, style = MaterialTheme.typography.bodyLarge)
            post.imagePath?.let { path ->
                var loadImage by remember(post.id, state.saveData) { mutableStateOf(!state.saveData) }
                if (loadImage) LivePhoto(path, post.author, Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(14.dp)))
                else OutlinedButton({ loadImage = true }) { Text("Charger la photo") }
            }
            if (state.api.isVibely) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(enabled = !state.busy, onClick = { state.action { state.reactTo(post) } }) { Text("${if (post.reacted) "♥" else "♡"} ${post.reactions}") }
                    TextButton(enabled = !state.busy, onClick = { if (showComments) showComments = false else state.action { comments = state.api.comments(post.id); showComments = true } }) { Text("Commentaires") }
                }
                TextButton(enabled = !state.busy, onClick = { reporting = true }) { Text("Signaler") }
                if (showComments) {
                    comments.forEach { Text("${it.author} · ${it.text}", style = MaterialTheme.typography.bodyMedium) }
                    OutlinedTextField(reply, { if (it.length <= 500) reply = it }, Modifier.fillMaxWidth(), label = { Text("Votre commentaire") }, enabled = !state.busy)
                    TextButton(enabled = reply.isNotBlank() && !state.busy, onClick = { state.action { state.api.comment(post.id, reply.trim()); reply = ""; comments = state.api.comments(post.id) } }) { Text("Envoyer") }
                }
            }
        }
    }
    if (reporting) AlertDialog(onDismissRequest = { reporting = false }, title = { Text("Signaler cette publication") },
        text = { OutlinedTextField(reason, { reason = it.take(500) }, label = { Text("Motif") }) },
        dismissButton = { TextButton({ reporting = false }) { Text("Annuler") } },
        confirmButton = { TextButton(enabled = reason.isNotBlank() && !state.busy, onClick = { state.action { state.api.reportPost(post.id, reason.trim()); reporting = false; state.notice = "Signalement transmis." } }) { Text("Envoyer") } })
}

@Composable
internal fun CreatePost(state: LiveState) {
    var draft by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<PickedPhoto?>(null) }
    val picker = rememberPhotoPicker({ photo = it }, { state.error = it })
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Partagez votre vibe", style = MaterialTheme.typography.headlineMedium)
        Text("Une idée, une question ou un moment de votre journée.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(draft, { if (it.length <= 500) draft = it }, Modifier.fillMaxWidth().heightIn(min = 150.dp), label = { Text("Votre publication") }, supportingText = { Text("${draft.length}/500") }, enabled = !state.busy)
        if (state.api.isVibely) {
            OutlinedButton(onClick = picker, enabled = !state.busy) { Text(if (photo == null) "Ajouter une photo" else "Changer la photo") }
            photo?.let { Text(it.fileName); TextButton({ photo = null }) { Text("Retirer la photo") } }
        }
        Button(enabled = (draft.isNotBlank() || photo != null) && !state.busy, onClick = { state.action {
            val post = if (photo != null && state.api.isVibely) state.api.publishPhoto(draft.trim(), photo!!) else state.api.publish(draft.trim())
            state.feed = listOf(post) + state.feed; draft = ""; photo = null; state.destination = org.example.tinder.ui.Destination.Feed
        } }) { Text("Publier") }
    }
}

@Composable
internal fun VibelyExplore(state: LiveState) {
    var safety by remember { mutableStateOf<org.example.tinder.api.UserResponse?>(null) }
    safety?.let { person -> LiveSafety(state,person.uid,person.displayName) { safety = null } }
    var requests by remember { mutableStateOf<List<org.example.tinder.api.UserResponse>>(emptyList()) }
    var requested by remember { mutableStateOf(setOf<String>()) }
    LaunchedEffect(state.api.isVibely) { if (state.api.isVibely) state.action { requests = state.api.friendRequests() } }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Rencontrez votre communauté", style = MaterialTheme.typography.headlineMedium); Text("Découvrez des étudiants et leurs centres d’intérêt.") }
        if (requests.isNotEmpty()) item { Text("Demandes d’amitié", style = MaterialTheme.typography.titleLarge) }
        items(requests, key = { "request-${it.uid}" }) { user ->
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(user.displayName, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton(enabled = !state.busy, onClick = { state.action { state.api.acceptFriend(user.uid)
                        requests = requests.filterNot { it.uid == user.uid }
                        state.conversations = state.api.conversations()
                        state.notice = "Vous pouvez maintenant discuter avec ${user.displayName}." } }) { Text("Accepter") }
                }
            }
        }
        if (state.profiles.isEmpty()) item { Text(if (state.discoveryUnavailable) "Impossible de charger les profils. Actualisez pour réessayer." else "Aucun profil à découvrir pour le moment.") }
        items(state.profiles, key = { it.user.uid }) { profile ->
            val user = profile.user
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LivePhoto(if (state.saveData) null else (user.photos.firstOrNull { it.isPrimary }?.storagePath ?: user.photos.firstOrNull()?.storagePath), user.displayName, Modifier.size(56.dp).clip(CircleShape))
                        Column(Modifier.weight(1f)) { Text(user.displayName, style = MaterialTheme.typography.titleMedium); if (user.isVerified) Text("Étudiant vérifié", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall) }
                    }
                    TextButton(onClick = { safety = user }) { Text("Signaler ou bloquer") }
                    user.bio?.let { Text(it) }
                    if (user.interests.isNotEmpty()) Text(user.interests.joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (state.api.isVibely) OutlinedButton(enabled = !state.busy && user.uid !in requested, onClick = { state.action { state.api.requestFriend(user.uid); requested = requested + user.uid } }) { Text(if (user.uid in requested) "Demande envoyée" else "Ajouter en ami") }
                }
            }
        }
        if (state.nextCursor != null) item { TextButton(enabled = !state.busy, onClick = { state.action { state.loadDiscovery(true) } }) { Text("Voir plus") } }
    }
}

@Composable
internal fun CirclesScreen(state: LiveState) {
    var circles by remember { mutableStateOf<List<CircleDto>>(emptyList()) }
    var selected by remember { mutableStateOf<CircleDto?>(null) }
    var posts by remember { mutableStateOf<List<CommunityPost>>(emptyList()) }
    var name by remember { mutableStateOf("") }; var description by remember { mutableStateOf("") }; var draft by remember { mutableStateOf("") }; var invite by remember { mutableStateOf("") }
    LaunchedEffect(state.api.isVibely) { if (state.api.isVibely) state.action { circles = state.api.circles() } }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Vos cercles", style = MaterialTheme.typography.headlineMedium); Text("Un espace privé pour vos communautés.") }
        if (!state.api.isVibely) item { Text("Les cercles nécessitent le nouveau service Vibely.") }
        else if (selected == null) {
            item {
                OutlinedTextField(name, { if (it.length <= 64) name = it }, Modifier.fillMaxWidth(), label = { Text("Nom du cercle") })
                OutlinedTextField(description, { if (it.length <= 300) description = it }, Modifier.fillMaxWidth(), label = { Text("Description") })
                Button(enabled = name.trim().length >= 2 && !state.busy, onClick = { state.action { state.api.createCircle(name.trim(), description.trim()); circles = state.api.circles(); name = ""; description = "" } }) { Text("Créer un cercle") }
            }
            if (circles.isEmpty()) item { Text("Vous n’avez pas encore de cercle.") }
            items(circles, key = { it.id }) { circle ->
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(circle.name, style = MaterialTheme.typography.titleMedium); Text(circle.description); Text(circle.role, style = MaterialTheme.typography.labelSmall)
                        if (circle.role == "INVITED") TextButton(enabled = !state.busy, onClick = { state.action { state.api.acceptCircle(circle.id); circles = state.api.circles() } }) { Text("Accepter l’invitation") }
                        else TextButton(enabled = !state.busy, onClick = { state.action { posts = state.api.circleFeed(circle.id); selected = circle } }) { Text("Ouvrir") }
                    }
                }
            }
        } else {
            val circle = selected!!
            item {
                TextButton({ selected = null }) { Text("← Tous les cercles") }; Text(circle.name, style = MaterialTheme.typography.titleLarge); Text(circle.description)
                OutlinedTextField(draft, { if (it.length <= 500) draft = it }, Modifier.fillMaxWidth(), label = { Text("Écrire au cercle") })
                Button(enabled = draft.isNotBlank() && !state.busy, onClick = { state.action { val post = state.api.publishInCircle(circle.id, draft.trim()); posts = listOf(post) + posts; draft = "" } }) { Text("Publier") }
                if (circle.role == "OWNER" || circle.role == "ADMIN") {
                    val people = (state.conversations.map { it.otherUser.uid to it.otherUser.displayName } +
                        state.profiles.map { it.user.uid to it.user.displayName }).distinctBy { it.first }
                    var expanded by remember(circle.id) { mutableStateOf(false) }
                    val sent = remember(circle.id) { mutableStateListOf<String>() }
                    OutlinedTextField(invite, { invite = it; expanded = true }, Modifier.fillMaxWidth(),
                        label = { Text("Inviter par nom") }, singleLine = true)
                    TextButton({ expanded = !expanded }) { Text(if (expanded) "Fermer la liste" else "Choisir un étudiant") }
                    if (expanded) {
                        val candidates = people.filter { it.second.contains(invite.trim(), ignoreCase=true) && it.first !in sent }.take(8)
                        if (candidates.isEmpty()) Text("Aucun étudiant trouvé dans vos contacts ou dans Explorer.")
                        candidates.forEach { (uid, label) ->
                            TextButton(enabled = !state.busy, onClick = { state.action {
                                state.api.invite(circle.id, uid)
                                sent.add(uid)
                                invite = ""
                                expanded = false
                                state.notice = "Invitation envoyée à $label."
                            } }) { Text("Inviter $label") }
                        }
                    }
                }
            }
            if (posts.isEmpty()) item { Text("Aucune publication dans ce cercle.") }
            items(posts, key = { it.id }) { post -> Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) { Column(Modifier.fillMaxWidth().padding(16.dp)) { Text(post.author, style = MaterialTheme.typography.titleSmall); Text(post.text) } } }
        }
    }
}
