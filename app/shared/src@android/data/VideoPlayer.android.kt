package com.sebxcode.vibely.data

import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.layout.aspectRatio
import com.sebxcode.vibely.ui.t
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

@Composable
actual fun VideoPlayer(bytes: ByteArray, modifier: Modifier) = key(bytes) {
    val cacheDir = LocalContext.current.cacheDir
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var started by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var file by remember { mutableStateOf<File?>(null) }
    var videoView by remember { mutableStateOf<VideoView?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { videoView?.pause() }

    if (started && !failed) {
        LaunchedEffect(Unit) {
            var tempFile: File? = null
            try {
                withContext(Dispatchers.IO) {
                    val destination = File.createTempFile("vibely-video-", ".mp4", cacheDir)
                    tempFile = destination
                    destination.writeBytes(bytes)
                }
                file = tempFile
                awaitCancellation()
            } catch (_: IOException) {
                failed = true
            } finally {
                tempFile?.delete()
            }
        }
    }

    val source = file
    when {
        failed -> VideoPlayerPlaceholder(modifier, t("Impossible de lire la vidéo.", "Unable to play this video."))
        !started -> VideoPlayerPlaceholder(modifier, t("Lire la vidéo", "Play video")) { started = true }
        source == null -> VideoPlayerPlaceholder(modifier, t("Chargement de la vidéo…", "Loading video…"))
        else -> AndroidView(
            modifier = modifier.aspectRatio(16f / 9f),
            factory = { context ->
                VideoView(context).apply {
                    contentDescription = "Lecteur vidéo"
                    val controller = MediaController(context)
                    setMediaController(controller)
                    setOnPreparedListener {
                        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) start()
                    }
                    setOnErrorListener { _, _, _ ->
                        failed = true
                        true
                    }
                    setVideoPath(source.path)
                    videoView = this
                }
            },
            onRelease = { view ->
                view.setMediaController(null)
                view.stopPlayback()
                videoView = null
            },
        )
    }
}
