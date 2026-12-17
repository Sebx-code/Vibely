package com.sebxcode.vibely.live

import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.sebxcode.vibely.api.MessageResponse
import com.sebxcode.vibely.data.ChatMedia
import com.sebxcode.vibely.data.ChatVoicePlayer
import com.sebxcode.vibely.data.VibelyApi
import com.sebxcode.vibely.data.rememberChatVoicePlayer
import com.sebxcode.vibely.ui.VTextButton
import com.sebxcode.vibely.ui.t

@Composable
internal fun rememberChatVoicePlayback(state: LiveState): ChatVoicePlayback {
    val scope = rememberCoroutineScope()
    val playback = remember(scope, state) {
        ChatVoicePlayback(scope) {
            state.error = state.api.copy("Impossible de lire ce message vocal.", "Can’t play this voice message.")
        }
    }
    val player = rememberChatVoicePlayer(playback::stop, playback::fail)
    SideEffect { playback.player = player }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { playback.stop() }
    DisposableEffect(playback) { onDispose { playback.stop() } }
    return playback
}

internal class ChatVoicePlayback(private val scope: CoroutineScope, private val onFailure: () -> Unit) {
    var player by mutableStateOf<ChatVoicePlayer?>(null)
    var recording by mutableStateOf(false)
    var current by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    private var request: Job? = null

    fun toggle(id: String, load: suspend () -> ByteArray) {
        val audio = player ?: return
        if (recording) return
        val wasCurrent = current == id
        stop()
        if (wasCurrent) return
        current = id
        loading = true
        request = scope.launch {
            try {
                val wav = load()
                loading = false
                audio.play(wav)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                fail()
            }
        }
    }

    fun fail() {
        stop()
        onFailure()
    }

    fun stop() {
        request?.cancel()
        request = null
        player?.stop()
        loading = false
        current = null
    }
}

@Composable
internal fun ChatVoiceMessage(api: VibelyApi, message: MessageResponse, playback: ChatVoicePlayback) {
    ChatVoiceButton(message.id, message.audioDurationMillis, playback) {
        api.fetchChatAttachment(message.conversationId, message.id, ChatMedia.AUDIO)
    }
}

@Composable
internal fun ChatVoiceButton(id: String, duration: Int?, playback: ChatVoicePlayback, load: suspend () -> ByteArray) {
    val suffix = duration?.let { " · ${voiceTime(it)}" }.orEmpty()
    val label = when {
        playback.player == null -> t("Message vocal", "Voice message")
        playback.current == id && playback.loading -> t("Chargement…", "Loading…")
        playback.current == id -> t("Arrêter la lecture", "Stop playback")
        else -> t("Écouter le vocal", "Play voice message")
    } + suffix
    if (playback.player == null) Text(label)
    else VTextButton({ playback.toggle(id, load) }, enabled = !playback.recording) { Text(label) }
}

internal fun voiceTime(millis: Int): String {
    val seconds = millis / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
