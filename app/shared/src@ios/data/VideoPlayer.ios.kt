package com.sebxcode.vibely.data

import androidx.compose.foundation.layout.aspectRatio
import com.sebxcode.vibely.ui.t
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitViewController
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVKit.AVPlayerViewController
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.create
import platform.Foundation.writeToURL

@OptIn(BetaInteropApi::class, ExperimentalComposeUiApi::class, ExperimentalForeignApi::class)
@Composable
actual fun VideoPlayer(bytes: ByteArray, modifier: Modifier) = key(bytes) {
    var started by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var file by remember { mutableStateOf<NSURL?>(null) }

    if (started && !failed) {
        LaunchedEffect(Unit) {
            val path = NSTemporaryDirectory().trimEnd('/') + "/vibely-video-${NSUUID().UUIDString}.mp4"
            val destination = NSURL.fileURLWithPath(path)
            try {
                val written = withContext(Dispatchers.Default) {
                    bytes.isNotEmpty() && bytes.usePinned { pinned ->
                        NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
                            .writeToURL(destination, atomically = true)
                    }
                }
                if (written) {
                    file = destination
                    awaitCancellation()
                } else {
                    failed = true
                }
            } finally {
                NSFileManager.defaultManager.removeItemAtURL(destination, error = null)
            }
        }
    }

    val source = file
    when {
        failed -> VideoPlayerPlaceholder(modifier, t("Impossible de lire la vidéo.", "Unable to play this video."))
        !started -> VideoPlayerPlaceholder(modifier, t("Lire la vidéo", "Play video")) { started = true }
        source == null -> VideoPlayerPlaceholder(modifier, t("Chargement de la vidéo…", "Loading video…"))
        else -> UIKitViewController(
            modifier = modifier.aspectRatio(16f / 9f),
            properties = UIKitInteropProperties(isNativeAccessibilityEnabled = true),
            factory = {
                AVPlayerViewController().apply {
                    player = AVPlayer(uRL = source).also { it.play() }
                    showsPlaybackControls = true
                }
            },
            onRelease = { controller ->
                controller.player?.pause()
                controller.player = null
            },
        )
    }
}
