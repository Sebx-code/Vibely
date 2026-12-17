package org.example.tinder.data

import org.example.tinder.ui.t
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
actual fun VideoPlayer(bytes: ByteArray, modifier: Modifier) {
    VideoPlayerPlaceholder(modifier, t("Lecture vidéo indisponible sur cet appareil.", "Video playback unavailable on this device."))
}
