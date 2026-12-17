package com.sebxcode.vibely.live

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import com.sebxcode.vibely.api.MessageResponse
import com.sebxcode.vibely.api.VOICE_MAX_SECONDS
import com.sebxcode.vibely.api.VoiceWav
import com.sebxcode.vibely.data.ChatAttachment
import com.sebxcode.vibely.data.ChatMedia
import com.sebxcode.vibely.data.VibelyApi
import com.sebxcode.vibely.data.VoiceCaptureFailure
import com.sebxcode.vibely.data.rememberChatVoiceRecorder
import com.sebxcode.vibely.data.rememberPhotoPicker
import com.sebxcode.vibely.ui.VButton
import com.sebxcode.vibely.ui.VTextButton
import com.sebxcode.vibely.ui.t
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlin.time.TimeSource

@Composable
internal fun ChatAttachmentComposer(state: LiveState, chat: String, playback: ChatVoicePlayback) {
    var draft by remember { mutableStateOf<ChatAttachment?>(null) }
    var startedAt by remember { mutableStateOf<TimeSource.Monotonic.ValueTimeMark?>(null) }
    var elapsed by remember { mutableIntStateOf(0) }
    val owner = state.api.session?.uid
    val current = { state.selected?.id == chat && state.api.session?.uid == owner }
    val pick = rememberPhotoPicker(
        onPicked = { photo ->
            if (current() && photo != null) {
                if (photo.mimeType == "image/jpeg" || photo.mimeType == "image/png") {
                    draft = ChatAttachment(ChatMedia.IMAGE, photo.bytes, photo.mimeType)
                } else {
                    state.error = state.api.copy("Choisis une image JPEG ou PNG.", "Choose a JPEG or PNG image.")
                }
            }
        },
        onError = {
            if (current()) state.error = state.api.copy("Impossible d’importer cette photo (5 Mo maximum).", "Can’t import this photo (up to 5 MB).")
        }
    )
    val recorder = rememberChatVoiceRecorder(
        onStart = {
            playback.recording = true
            elapsed = 0
            startedAt = TimeSource.Monotonic.markNow()
        },
        onComplete = { wav ->
            startedAt = null
            playback.recording = false
            if (current()) draft = ChatAttachment(ChatMedia.AUDIO, wav, ChatMedia.AUDIO.mime)
        },
        onFailure = { failure ->
            startedAt = null
            playback.recording = false
            if (current()) state.error = when (failure) {
                VoiceCaptureFailure.PERMISSION -> state.api.copy(
                    "Autorise le microphone dans les réglages de Vibely pour enregistrer un message.",
                    "Allow microphone access in Vibely’s settings to record a message."
                )
                VoiceCaptureFailure.RECORDING -> state.api.copy("Enregistrement interrompu.", "Recording interrupted.")
                VoiceCaptureFailure.TOO_SHORT -> state.api.copy("Enregistre un message un peu plus long.", "Record a slightly longer message.")
            }
        }
    )
    val recording = startedAt
    LaunchedEffect(recording) {
        if (recording != null) {
            while (true) {
                elapsed = recording.elapsedNow().inWholeSeconds.toInt().coerceAtMost(VOICE_MAX_SECONDS)
                if (elapsed == VOICE_MAX_SECONDS) {
                    recorder?.finish()
                    break
                }
                delay(200)
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        recorder?.cancel()
        startedAt = null
        playback.recording = false
    }

    val attachment = draft
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        when {
            recording != null -> {
                Text(t("Enregistrement · ${voiceTime(elapsed * 1000)}", "Recording · ${voiceTime(elapsed * 1000)}"),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                VTextButton({ recorder?.finish() }) { Text(t("Terminer", "Finish")) }
                VTextButton({
                    recorder?.cancel()
                    startedAt = null
                    playback.recording = false
                }) { Text(t("Annuler", "Cancel")) }
            }
            attachment == null -> {
                VTextButton(pick, enabled = !state.busy) { Text(t("Ajouter une photo", "Add photo")) }
                if (recorder != null) {
                    VTextButton({
                        playback.stop()
                        recorder.start()
                    }, enabled = !state.busy) { Text(t("Enregistrer un vocal", "Record voice message")) }
                }
            }
            else -> {
                if (attachment.kind == ChatMedia.AUDIO) {
                    ChatVoiceButton(attachment.key, VoiceWav.durationMillis(attachment.bytes), playback) { attachment.bytes }
                } else {
                    Text(t("Photo sélectionnée", "Photo selected"), style = MaterialTheme.typography.bodyMedium)
                }
                VTextButton({
                    if (playback.current == attachment.key) playback.stop()
                    draft = null
                }, enabled = !state.busy) { Text(t("Annuler", "Cancel")) }
                VButton(
                    {
                        if (playback.current == attachment.key) playback.stop()
                        state.sendChatAttachment(chat, attachment) { draft = null }
                    },
                    enabled = !state.busy
                ) { Text(t("Envoyer", "Send")) }
            }
        }
    }
}

@Composable
internal fun ChatPhoto(api: VibelyApi, message: MessageResponse) {
    val owner = api.session?.uid
    var image by remember(message.id, owner) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(message.id, owner) { mutableStateOf(false) }
    var attempt by remember(message.id, owner) { mutableStateOf(0) }
    LaunchedEffect(message.id, owner, attempt) {
        failed = false
        try {
            val bytes = api.fetchChatAttachment(message.conversationId, message.id, ChatMedia.IMAGE)
            image = withContext(Dispatchers.Default) { bytes.decodeToImageBitmap() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    Box(
        Modifier.size(width = 240.dp, height = 160.dp).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val bitmap = image
        when {
            bitmap != null -> Image(bitmap, t("Photo dans la conversation", "Photo in the chat"), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            failed -> VTextButton({ attempt++ }) { Text(t("Recharger la photo", "Reload photo")) }
            else -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        }
    }
}
