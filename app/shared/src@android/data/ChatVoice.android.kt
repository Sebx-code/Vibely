package com.sebxcode.vibely.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import com.sebxcode.vibely.api.VOICE_MAX_PCM_BYTES
import com.sebxcode.vibely.api.VOICE_SAMPLE_RATE
import com.sebxcode.vibely.api.VoiceWav
import java.util.concurrent.atomic.AtomicBoolean

@Composable
internal actual fun rememberChatVoiceRecorder(
    onStart: () -> Unit,
    onComplete: (ByteArray) -> Unit,
    onFailure: (VoiceCaptureFailure) -> Unit
): ChatVoiceRecorder? {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val started = rememberUpdatedState(onStart)
    val completed = rememberUpdatedState(onComplete)
    val failed = rememberUpdatedState(onFailure)
    val capture = remember(context) {
        AndroidVoiceCapture(scope, { started.value() }, { completed.value(it) }, { failed.value(it) })
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        capture.onPermission(allowed)
    }
    DisposableEffect(capture) { onDispose { capture.cancel() } }
    return remember(context, capture, permission) {
        object : ChatVoiceRecorder {
            override fun start() {
                if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    capture.record()
                } else if (capture.awaitPermission()) {
                    try {
                        permission.launch(Manifest.permission.RECORD_AUDIO)
                    } catch (_: Exception) {
                        capture.onPermission(false)
                    }
                }
            }

            override fun finish() = capture.finish()
            override fun cancel() = capture.cancel()
        }
    }
}

private class AndroidVoiceCapture(
    private val scope: CoroutineScope,
    private val onStart: () -> Unit,
    private val onComplete: (ByteArray) -> Unit,
    private val onFailure: (VoiceCaptureFailure) -> Unit
) {
    private var waitingPermission = false
    private var job: Job? = null
    private val finishing = AtomicBoolean()

    fun awaitPermission(): Boolean {
        if (waitingPermission || job != null) return false
        waitingPermission = true
        return true
    }

    fun onPermission(allowed: Boolean) {
        if (!waitingPermission) return
        waitingPermission = false
        if (allowed) record() else onFailure(VoiceCaptureFailure.PERMISSION)
    }

    @SuppressLint("MissingPermission")
    fun record() {
        if (job != null || waitingPermission) return
        finishing.set(false)
        job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val (pcm, length) = withContext(Dispatchers.IO) { capturePcm() }
                val wav = runCatching { VoiceWav.encode(pcm, length = length) }.getOrNull()
                if (wav == null) onFailure(VoiceCaptureFailure.TOO_SHORT) else onComplete(wav)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onFailure(VoiceCaptureFailure.RECORDING)
            } finally {
                if (job === coroutineContext[Job]) job = null
            }
        }
        onStart()
        job?.start()
    }

    @SuppressLint("MissingPermission")
    private suspend fun capturePcm(): Pair<ByteArray, Int> {
        val minBuffer = AudioRecord.getMinBufferSize(
            VOICE_SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        check(minBuffer > 0)
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC, VOICE_SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuffer, 4096)
        )
        val pcm = ByteArray(VOICE_MAX_PCM_BYTES)
        val samples = ShortArray(1024)
        var offset = 0
        try {
            check(recorder.state == AudioRecord.STATE_INITIALIZED)
            recorder.startRecording()
            check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            while (!finishing.get() && offset < pcm.size) {
                currentCoroutineContext().ensureActive()
                val count = recorder.read(samples, 0, minOf(samples.size, (pcm.size - offset) / 2), AudioRecord.READ_NON_BLOCKING)
                check(count >= 0)
                for (i in 0 until count) {
                    val sample = samples[i].toInt()
                    pcm[offset++] = sample.toByte()
                    pcm[offset++] = (sample shr 8).toByte()
                }
                if (count == 0) delay(15)
            }
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
        }
        return pcm to offset
    }

    fun finish() {
        finishing.set(true)
    }

    fun cancel() {
        waitingPermission = false
        job?.cancel()
        job = null
    }
}

@Composable
internal actual fun rememberChatVoicePlayer(onEnd: () -> Unit, onFailure: () -> Unit): ChatVoicePlayer? {
    val context = LocalContext.current
    val ended = rememberUpdatedState(onEnd)
    val failed = rememberUpdatedState(onFailure)
    val player = remember(context) { AndroidVoicePlayer(context, { ended.value() }, { failed.value() }) }
    DisposableEffect(player) { onDispose { player.stop() } }
    return player
}

private class AndroidVoicePlayer(
    context: Context,
    private val onEnd: () -> Unit,
    private val onFailure: () -> Unit
) : ChatVoicePlayer {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private var player: MediaPlayer? = null
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change < 0 && player != null) {
            stop()
            onEnd()
        }
    }
    private val focus = if (Build.VERSION.SDK_INT >= 26) {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener(focusListener)
            .build()
    } else null
    private var focusHeld = false

    @Suppress("DEPRECATION")
    override fun play(bytes: ByteArray) {
        stop()
        try {
            focusHeld = if (Build.VERSION.SDK_INT >= 26 && focus != null) {
                audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                audio.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT) ==
                    AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
            check(focusHeld)
            val next = MediaPlayer().also { player = it }
            next.setAudioAttributes(attributes)
            next.setDataSource(VoiceDataSource(bytes))
            next.setOnPreparedListener { it.start() }
            next.setOnCompletionListener { stop(); onEnd() }
            next.setOnErrorListener { _, _, _ -> stop(); onFailure(); true }
            next.prepareAsync()
        } catch (_: Exception) {
            stop()
            onFailure()
        }
    }

    @Suppress("DEPRECATION")
    override fun stop() {
        player?.release()
        player = null
        if (focusHeld) {
            focusHeld = false
            if (Build.VERSION.SDK_INT >= 26 && focus != null) audio.abandonAudioFocusRequest(focus)
            else audio.abandonAudioFocus(focusListener)
        }
    }
}

private class VoiceDataSource(private val bytes: ByteArray) : MediaDataSource() {
    override fun getSize(): Long = bytes.size.toLong()

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position < 0 || position >= bytes.size) return -1
        val start = position.toInt()
        val end = start + minOf(size, bytes.size - start)
        bytes.copyInto(buffer, offset, start, end)
        return end - start
    }

    override fun close() = Unit
}
