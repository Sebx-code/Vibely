package org.example.tinder.live

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import org.example.tinder.api.DiscoveryProfile
import org.example.tinder.data.*
import org.example.tinder.ui.*

@Composable
fun BackendApp(
    dark: Boolean = false,
    themeLabel: String = "Système",
    onToggleDark: () -> Unit = {},
    reducedMotion: Boolean = false
) {
    val scope = rememberCoroutineScope()
    val api = remember { TinderApi(ConnectionConfig(platformApiUrl(), ClientDefaults.firebaseWebApiKey, useVibely = platformAuthEmulatorUrl() == null)) }
    val state = remember { LiveState(api, scope) }
    DisposableEffect(api) { onDispose { api.close() } }
    CompositionLocalProvider(LocalTinderApi provides api) {
        val stage = when {
            !state.authenticated -> "login"
            state.needsProfile -> "create_profile"
            state.me == null -> "loading"
            state.verification?.status != org.example.tinder.api.StudentStatus.APPROVED -> "verification"
            else -> "shell"
        }
        AnimatedContent(
            targetState = stage,
            transitionSpec = {
                fadeIn(tween(if (reducedMotion) 0 else 220)) togetherWith
                    fadeOut(tween(if (reducedMotion) 0 else 180))
            },
            label = "backendStage"
        ) { current ->
            when (current) {
                "login" -> LoginScreen(state)
                "create_profile" -> AccountEditor(state, true)
                "verification" -> VerificationScreen(state)
                "loading" -> Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Brand()
                        Feedback(state)
                        if(state.accountDeletionPending) PrimaryButton("Terminer la suppression",enabled=!state.busy) {
                            state.action {state.api.deleteAccount();state.signOut()}
                        }
                        ActionButton("Charger mon profil", Modifier.fillMaxWidth(), enabled = !state.busy, loading = state.busy) {
                            state.action { state.loadAccount() }
                        }
                        TextButton(state::signOut, enabled = !state.busy) { Text("Déconnexion") }
                    }
                }
                else -> LiveShell(state, dark, themeLabel, onToggleDark, reducedMotion, state::signOut)
            }
        }
    }
}

@Composable
internal fun Feedback(state: LiveState) {
    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = TinderColors.Primary)
    state.error?.let { msg ->
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                msg,
                Modifier.padding(12.dp),
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
    state.notice?.let { msg ->
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                msg,
                Modifier.padding(12.dp),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun LiveShell(
    state: LiveState,
    dark: Boolean,
    themeLabel: String,
    onToggleDark: () -> Unit,
    reducedMotion: Boolean,
    signOut: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }

    if (help) HelpScreen(state) { help = false }
    LaunchedEffect(state.destination, state.selected?.id) {
        if (state.destination == Destination.Messages) {
            while (true) {
                state.poll()
                delay(if (state.api.isVibely) 30000 else 5000)
            }
        }
    }

    LaunchedEffect(state.destination, state.selected?.id) {
        val id = state.selected?.id
        if (state.api.isVibely && state.destination == Destination.Messages && id != null) {
            try { state.api.watchMessages(id) { state.poll() } }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { /* Le polling continue en secours. */ }
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()
    ) {
        val wide = maxWidth >= 840.dp
        val chatting = state.destination == Destination.Messages && state.selected != null
        val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0

        Row(Modifier.fillMaxSize()) {
            if (wide) {
                LiveSidebar(
                    state = state,
                    dark = dark,
                    themeLabel = themeLabel,
                    onToggleDark = onToggleDark,
                    onHelp = { help = true },
                    onSignOut = signOut
                )
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    if (!wide && !chatting && !keyboardOpen) {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                            listOf(Destination.Feed, Destination.Explore, Destination.Create, Destination.Circles, Destination.Messages).forEach { dest ->
                                val selected = state.destination == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { state.destination = dest },
                                    icon = {
                                        Glyph(
                                            dest.name,
                                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    label = {
                                        Text(
                                            dest.fr,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            ) { padding ->
                Column(Modifier.fillMaxSize().padding(padding)) {
                    if (!chatting) {
                        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp).heightIn(min = 58.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!wide && state.destination == Destination.Feed) {
                                    Box(Modifier.weight(1f)) { Brand() }
                                } else {
                                    Text(
                                        state.destination.fr,
                                        Modifier.weight(1f),
                                        style = MaterialTheme.typography.titleLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton({ state.destination = Destination.Profile }) { Text("Profil") }
                                TextButton({ help = true }) { Text("Aide") }
                                IconAction("rewind", "Actualiser", { state.action { state.loadAccount() } })
                                if (!wide) {
                                    Box {
                                        IconAction("more", "Options", { menu = true })
                                        DropdownMenu(menu, { menu = false }) {
                                            DropdownMenuItem(
                                                text = { Text("Thème : $themeLabel (changer)") },
                                                onClick = { onToggleDark(); menu = false }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Déconnexion") },
                                                enabled = !state.busy,
                                                onClick = { menu = false; signOut() }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }

                    Feedback(state)

                    Box(Modifier.weight(1f)) {
                        when (state.destination) {
                            Destination.Feed -> CommunityFeed(state)
                            Destination.Discovery, Destination.Explore -> VibelyExplore(state)
                            Destination.Create -> CreatePost(state)
                            Destination.Circles -> CirclesScreen(state)
                            Destination.Messages -> LiveMessages(state)
                            Destination.Profile -> AccountEditor(state, false)
                        }
                    }
                }
            }
        }
    }


}

@Composable
private fun LiveSidebar(
    state: LiveState,
    dark: Boolean,
    themeLabel: String,
    onToggleDark: () -> Unit,
    onHelp: () -> Unit,
    onSignOut: () -> Unit
) {
    val myPhoto = state.me?.photos?.firstOrNull { it.isPrimary }?.storagePath
        ?: state.me?.photos?.firstOrNull()?.storagePath

    Column(
        Modifier.width(296.dp).fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.padding(bottom = 8.dp)) { Brand() }

        Surface(
            onClick = { state.destination = Destination.Profile },
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LivePhoto(myPhoto, state.me?.displayName ?: "Moi", Modifier.size(44.dp).clip(CircleShape))
                Column(Modifier.weight(1f)) {
                    Text(
                        state.me?.displayName.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Mon profil",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Glyph("next", modifier = Modifier.size(18.dp))
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(Destination.Feed, Destination.Explore, Destination.Create, Destination.Circles, Destination.Messages).forEach { dest ->
                val selected = state.destination == dest
                Surface(
                    onClick = { state.destination = dest },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Glyph(
                            dest.name,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            dest.fr,
                            Modifier.weight(1f),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                        if (dest == Destination.Messages && state.conversations.isNotEmpty()) {
                            Text(
                                "${state.conversations.size}",
                                Modifier.background(TinderColors.Primary, CircleShape)
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }

        if (state.conversations.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Text(
                "Vos conversations",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                state.conversations.take(6).forEach { conv ->
                    Column(
                        Modifier.width(56.dp).clickable(enabled = !state.busy) { state.open(conv) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LivePhoto(
                            conv.otherUser.primaryPhotoPath,
                            conv.otherUser.displayName,
                            Modifier.size(52.dp).clip(CircleShape)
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
        }

        Spacer(Modifier.weight(1f))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onHelp) { Text("Assistant") }
            TextButton(onToggleDark) { Text("Thème : $themeLabel") }
        }
        OutlinedButton(
            onSignOut,
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        ) { Text("Déconnexion") }
    }
}
