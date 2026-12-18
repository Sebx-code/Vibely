package com.sebxcode.vibely.live

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.*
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.sebxcode.vibely.api.DiscoveryProfile
import com.sebxcode.vibely.data.*
import com.sebxcode.vibely.ui.*

@Composable
fun BackendApp(
    preferences: DevicePreferences = MemoryPreferences,
    dark: Boolean = false,
    themeLabel: String = "Système",
    onToggleDark: () -> Unit = {},
    reducedMotion: Boolean = false
) {
    val scope = rememberCoroutineScope()
    val vault = rememberDeviceVault()
    val api = remember { VibelyApi(ConnectionConfig(platformApiUrl(), ClientDefaults.firebaseWebApiKey,
        useVibely = platformAuthEmulatorUrl() == null), vault = vault) }
    val state = remember { LiveState(api, scope, preferences) }
    ErrorFeedback(state.actionFailures)
    val english = LocalEnglish.current
    SideEffect { api.english = english }
    LaunchedEffect(api) { if (state.restoring) state.restore() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                snapshotFlow { state.recoveryNeeded }.first { it }
                var waitMs = if (state.saveData) 10_000L else 3_000L
                while (state.recoveryNeeded) {
                    delay(waitMs)
                    state.resumeWhenOnline()
                    waitMs = (waitMs * 2).coerceAtMost(60_000L)
                }
            }
        }
    }
    DisposableEffect(api) { onDispose { api.close() } }
    CompositionLocalProvider(LocalVibelyApi provides api) {
        val stage = when {
            state.restoring -> "restoring"
            state.restorePending -> "reconnect"
            !state.authenticated -> "login"
            state.needsProfile -> "create_profile"
            state.me == null || state.verification == null -> "loading"
            !state.canReadFeed -> "verification"
            else -> "shell"
        }
        AnimatedContent(
            targetState = stage,
            transitionSpec = {
                fadeIn(tween(if (reducedMotion) QuickFade else 300, easing = EnterEasing)) togetherWith
                    fadeOut(tween(if (reducedMotion) QuickFade else 200, easing = FastOutLinearInEasing))
            },
            label = "backendStage"
        ) { current ->
            when (current) {
                "restoring" -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                "reconnect" -> Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Brand()
                    Feedback(state)
                    VButton({ scope.launch { state.restore() } }) { Text(t("Réessayer","Retry")) }
                    VTextButton(state::signOut) { Text(t("Oublier cette session","Forget this session")) }
                }
                "login" -> LoginScreen(state, themeLabel, onToggleDark)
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
                        if(state.accountDeletionPending) PrimaryButton(t("Terminer la suppression", "Finish deleting my account"),enabled=!state.busy) {
                            state.action {state.api.deleteAccount();state.signOut()}
                        }
                        ActionButton(t("Charger mon profil", "Load my profile"), Modifier.fillMaxWidth(), enabled = !state.busy, loading = state.busy) {
                            state.action { state.loadAccount() }
                        }
                        VTextButton(state::signOut, enabled = !state.busy) { Text(t("Déconnexion", "Sign out")) }
                    }
                }
                else -> LiveShell(state, dark, themeLabel, onToggleDark, reducedMotion, state::signOut)
            }
        }
    }
}

@Composable
internal fun Feedback(state: LiveState) {
    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    state.error?.let { Notice(it, Tone.Error) }
    state.notice?.let { message ->
        Notice(message, Tone.Success)
        val timeout = androidx.compose.ui.platform.LocalAccessibilityManager.current
            ?.calculateRecommendedTimeoutMillis(4000L, containsIcons = true, containsText = true) ?: 4000L
        LaunchedEffect(message, timeout) {
            delay(timeout)
            if (state.notice == message) state.notice = null
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LiveShell(
    state: LiveState,
    dark: Boolean,
    themeLabel: String,
    onToggleDark: () -> Unit,
    reducedMotion: Boolean,
    signOut: () -> Unit
) {
    val retryScope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }

    val inboxEnabled = state.api.isVibely && state.canParticipate
    if (inboxEnabled) SyncInbox(state)
    if (help) HelpScreen(state) { help = false }
    if (state.showVerification && !state.canParticipate) {
        ModalBottomSheet(onDismissRequest = { state.showVerification = false },
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            containerColor = MaterialTheme.colorScheme.surface) {
            VerificationScreen(state)
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, state.verification?.status, state.saveData) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (state.verification?.status == com.sebxcode.vibely.api.VerificationStatus.PENDING) {
                delay(if (state.saveData) 60_000L else 15_000L)
                state.checkPendingReview()
            }
        }
    }
    LaunchedEffect(lifecycle, state.destination, state.selected?.id, state.saveData) {
        if (state.destination != Destination.Messages) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val id = state.selected?.id
            val lock = kotlinx.coroutines.sync.Mutex()
            suspend fun refresh() {
                if (!lock.tryLock()) return
                try { state.poll() } finally { lock.unlock() }
            }
            if (state.api.isVibely && id != null) launch {
                try { state.api.watchMessages(id) { refresh() } }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { /* Periodic refresh remains available. */ }
            }
            while (true) {
                refresh()
                delay(when {
                    state.saveData -> 90_000L
                    state.api.isVibely -> 30_000L
                    else -> 5_000L
                })
            }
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
                        BottomTabs(state)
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
                                    Text(state.destination.label(), Modifier.weight(1f),
                                        style = MaterialTheme.typography.titleLarge)
                                }
                                if (!wide) IconAction("Profile", t("Profil", "Profile"), { state.destination = Destination.Profile })
                                if (inboxEnabled) NotificationBell(state)
                                if (wide || !inboxEnabled) IconAction("rewind", t("Actualiser", "Refresh"), { state.action { state.loadAccount() } })
                                if (!wide) {
                                    Box {
                                        IconAction("more", "Options", { menu = true })
                                        DropdownMenu(menu, { menu = false }) {
                                            val toggleLanguage = LocalSwitchLanguage.current
                                            if (inboxEnabled) DropdownMenuItem(
                                                text = { Text(t("Actualiser", "Refresh")) },
                                                enabled = !state.busy,
                                                onClick = { menu = false; state.action { state.loadAccount() } }
                                            )
                                            DropdownMenuItem(text = { Text(t("Aide", "Help")) },
                                                onClick = { menu = false; help = true })
                                            DropdownMenuItem(text = { Text(t("English", "Français")) },
                                                onClick = { menu = false; toggleLanguage() })
                                            DropdownMenuItem(
                                                text = { Text(t("Thème · $themeLabel", "Theme · $themeLabel")) },
                                                onClick = { onToggleDark(); menu = false }
                                            )
                                            DropdownMenuItem(
                                                text = { Text(t("Déconnexion", "Sign out")) },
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
                    if (state.recoveryNeeded && !state.busy) {
                        var probing by remember { mutableStateOf(false) }
                        VTextButton({
                            probing = true
                            retryScope.launch {
                                try { state.resumeWhenOnline() } finally { probing = false }
                            }
                        }, Modifier.fillMaxWidth(), enabled = !probing) {
                            Text(if (probing) t("Vérification du réseau…", "Checking connection…")
                                else t("Synchronisation en attente · Réessayer", "Sync pending · Retry"))
                        }
                    }

                    Box(Modifier.weight(1f).tabEntry(state.destination)) {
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
                LivePhoto(myPhoto, state.me?.displayName ?: t("Moi", "Me"), Modifier.size(44.dp).clip(CircleShape), avatarSize = 44.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        state.me?.displayName.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        t("Mon profil", "My profile"),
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
                    onClick = { state.navigateTo(dest) },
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
                            dest.label(),
                            Modifier.weight(1f),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                        if (dest == Destination.Messages && state.conversations.isNotEmpty()) {
                            Text(
                                "${state.conversations.size}",
                                Modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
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
                t("Tes discussions", "Your chats"),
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
                            Modifier.size(56.dp).clip(CircleShape), avatarSize = 56.dp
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
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            VTextButton(onHelp) { Text(t("Aide", "Help")) }
            VTextButton(onToggleDark) { Text(t("Thème · $themeLabel", "Theme · $themeLabel")) }
        }
        VTextButton(LocalSwitchLanguage.current) { Text(t("English", "Français")) }
        VOutlinedButton(
            onSignOut,
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        ) { Text(t("Déconnexion", "Sign out")) }
    }
}

@Composable
private fun BottomTabs(state: LiveState) {
    val tabs = listOf(Destination.Feed, Destination.Explore, Destination.Create, Destination.Circles, Destination.Messages)
    val c = MaterialTheme.colorScheme
    val scale = LocalDensity.current.fontScale
    Surface(color = c.surface) {
        Column {
            HorizontalDivider(color = c.outlineVariant)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // Keep all five actions reachable even with large system text.
                val largeText = maxWidth < 350.dp * scale
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth().selectableGroup()) {
                        tabs.forEach { tab ->
                            val current = state.destination == tab
                            val label = tab.label()
                            val ink = if (current) c.primary else c.onSurfaceVariant
                            Column(
                                Modifier.weight(1f).heightIn(min = if (largeText) 56.dp else 80.dp)
                                    .selectable(current, role = Role.Tab) { state.navigateTo(tab) }
                                    .semantics { if (largeText) contentDescription = label },
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(Modifier.widthIn(max = 64.dp).fillMaxWidth().height(32.dp)
                                    .background(if (current) MaterialTheme.vibe.selection else Color.Transparent, CircleShape),
                                    contentAlignment = Alignment.Center) {
                                    Glyph(tab.name, ink, filled = current)
                                }
                                if (!largeText) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(label, color = ink, style = MaterialTheme.typography.labelMedium,
                                        textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                    if (largeText) Text(state.destination.label(), Modifier.padding(bottom = 4.dp),
                        style = MaterialTheme.typography.labelMedium, color = c.primary)
                }
            }
        }
    }
}
