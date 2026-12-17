package com.sebxcode.vibely.data

import androidx.compose.runtime.*
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.launch
import com.sebxcode.vibely.api.VOICE_MAX_SECONDS
import com.sebxcode.vibely.api.VOICE_MAX_UPLOAD_BYTES
import com.sebxcode.vibely.api.VOICE_SAMPLE_RATE
import com.sebxcode.vibely.api.VoiceWav
import platform.AVFAudio.*
import platform.CoreAudioTypes.kAudioFormatLinearPCM
import platform.Foundation.*
import platform.darwin.NSObject
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class)
@Composable
internal actual fun rememberChatVoiceRecorder(
    onStart: () -> Unit,
    onComplete: (ByteArray) -> Unit,
    onFailure: (VoiceCaptureFailure) -> Unit
): ChatVoiceRecorder? {
    val scope = rememberCoroutineScope()
    val started = rememberUpdatedState(onStart)
    val completed = rememberUpdatedState(onComplete)
    val failed = rememberUpdatedState(onFailure)
    val recorder = remember(scope) {
        IosVoiceRecorder({ started.value() }, { completed.value(it) }, { failed.value(it) }) { action ->
            scope.launch { action() }
        }
    }
    ObserveVoiceInterruption { recorder.interrupt() }
    DisposableEffect(recorder) { onDispose { recorder.cancel() } }
    return recorder
}

@OptIn(ExperimentalForeignApi::class)
private class IosVoiceRecorder(
    private val onStart: () -> Unit,
    private val onComplete: (ByteArray) -> Unit,
    private val onFailure: (VoiceCaptureFailure) -> Unit,
    private val dispatch: (() -> Unit) -> Unit
) : ChatVoiceRecorder {
    private val session = AVAudioSession.sharedInstance()
    private var recorder: AVAudioRecorder? = null
    private var location: NSURL? = null
    private var waitingPermission = false
    private var permissionVersion = 0
    private var active = false
    private val delegate = object : NSObject(), AVAudioRecorderDelegateProtocol {
        override fun audioRecorderDidFinishRecording(recorder: AVAudioRecorder, successfully: Boolean) {
            if (this@IosVoiceRecorder.recorder !== recorder) return
            if (successfully) finish() else interrupt()
        }

        override fun audioRecorderEncodeErrorDidOccur(recorder: AVAudioRecorder, error: NSError?) {
            if (this@IosVoiceRecorder.recorder === recorder) interrupt()
        }
    }

    override fun start() {
        if (recorder != null || waitingPermission) return
        when (session.recordPermission()) {
            AVAudioSessionRecordPermissionGranted -> begin()
            AVAudioSessionRecordPermissionDenied -> onFailure(VoiceCaptureFailure.PERMISSION)
            else -> {
                waitingPermission = true
                val version = ++permissionVersion
                session.requestRecordPermission { allowed ->
                    dispatch {
                        if (waitingPermission && version == permissionVersion) {
                            waitingPermission = false
                            if (allowed) begin() else onFailure(VoiceCaptureFailure.PERMISSION)
                        }
                    }
                }
            }
        }
    }

    private fun begin() {
        try {
            check(session.setCategory(AVAudioSessionCategoryRecord, error = null))
            check(session.setActive(true, error = null))
            active = true
            val path = NSTemporaryDirectory().trimEnd('/') + "/vibely-voice-${NSUUID().UUIDString}.wav"
            val file = NSURL.fileURLWithPath(path).also { location = it }
            val settings = mapOf<Any?, Any>(
                AVFormatIDKey to kAudioFormatLinearPCM.toInt(),
                AVSampleRateKey to VOICE_SAMPLE_RATE.toDouble(),
                AVNumberOfChannelsKey to 1,
                AVLinearPCMBitDepthKey to 16,
                AVLinearPCMIsFloatKey to false,
                AVLinearPCMIsBigEndianKey to false
            )
            val next = AVAudioRecorder(uRL = file, settings = settings, error = null).also { recorder = it }
            check(next.prepareToRecord())
            check(NSFileManager.defaultManager.setAttributes(
                mapOf(NSFileProtectionKey to NSFileProtectionComplete), ofItemAtPath = path, error = null
            ))
            next.delegate = delegate
            check(next.recordForDuration(VOICE_MAX_SECONDS.toDouble()))
            onStart()
        } catch (_: Exception) {
            cancel()
            onFailure(VoiceCaptureFailure.RECORDING)
        }
    }

    override fun finish() {
        val file = location ?: return
        stopRecorder()
        val wav = try {
            val path = requireNotNull(file.path)
            val data = requireNotNull(NSFileManager.defaultManager.contentsAtPath(path))
            require(data.length in 1uL..VOICE_MAX_UPLOAD_BYTES.toULong())
            val bytes = ByteArray(data.length.toInt())
            bytes.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
            VoiceWav.normalize(bytes)
        } catch (_: Exception) {
            null
        } finally {
            removeFile()
        }
        if (wav == null) onFailure(VoiceCaptureFailure.TOO_SHORT) else onComplete(wav)
    }

    fun interrupt() {
        if (recorder == null) return
        cancel()
        onFailure(VoiceCaptureFailure.RECORDING)
    }

    override fun cancel() {
        waitingPermission = false
        permissionVersion++
        stopRecorder()
        removeFile()
    }

    private fun stopRecorder() {
        val current = recorder
        recorder = null
        current?.delegate = null
        current?.stop()
        if (active) {
            active = false
            session.setActive(false, AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, null)
        }
    }

    private fun removeFile() {
        location?.let { NSFileManager.defaultManager.removeItemAtURL(it, error = null) }
        location = null
    }
}

@OptIn(ExperimentalForeignApi::class)
@Composable
internal actual fun rememberChatVoicePlayer(onEnd: () -> Unit, onFailure: () -> Unit): ChatVoicePlayer? {
    val ended = rememberUpdatedState(onEnd)
    val failed = rememberUpdatedState(onFailure)
    val player = remember { IosVoicePlayer({ ended.value() }, { failed.value() }) }
    ObserveVoiceInterruption { player.interrupt() }
    DisposableEffect(player) { onDispose { player.stop() } }
    return player
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class IosVoicePlayer(private val onEnd: () -> Unit, private val onFailure: () -> Unit) : ChatVoicePlayer {
    private val session = AVAudioSession.sharedInstance()
    private var player: AVAudioPlayer? = null
    private var active = false
    private val delegate = object : NSObject(), AVAudioPlayerDelegateProtocol {
        override fun audioPlayerDidFinishPlaying(player: AVAudioPlayer, successfully: Boolean) {
            if (this@IosVoicePlayer.player !== player) return
            stop()
            if (successfully) onEnd() else onFailure()
        }

        override fun audioPlayerDecodeErrorDidOccur(player: AVAudioPlayer, error: NSError?) {
            if (this@IosVoicePlayer.player !== player) return
            stop()
            onFailure()
        }
    }

    override fun play(bytes: ByteArray) {
        stop()
        try {
            check(session.setCategory(AVAudioSessionCategoryPlayback, error = null))
            check(session.setActive(true, error = null))
            active = true
            val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
            val next = AVAudioPlayer(data = data, error = null).also { player = it }
            next.delegate = delegate
            check(next.play())
        } catch (_: Exception) {
            stop()
            onFailure()
        }
    }

    fun interrupt() {
        if (player == null) return
        stop()
        onEnd()
    }

    override fun stop() {
        val current = player
        player = null
        current?.delegate = null
        current?.stop()
        if (active) {
            active = false
            session.setActive(false, AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, null)
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
@Composable
private fun ObserveVoiceInterruption(onInterruption: () -> Unit) {
    val callback = rememberUpdatedState(onInterruption)
    DisposableEffect(Unit) {
        val center = NSNotificationCenter.defaultCenter
        val observer = center.addObserverForName(
            AVAudioSessionInterruptionNotification, null, NSOperationQueue.mainQueue
        ) { note ->
            val kind = note?.userInfo?.get(AVAudioSessionInterruptionTypeKey) as? NSNumber
            if (kind?.unsignedLongLongValue == AVAudioSessionInterruptionTypeBegan) callback.value()
        }
        onDispose { center.removeObserver(observer) }
    }
}
