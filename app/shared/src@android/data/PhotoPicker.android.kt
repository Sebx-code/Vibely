package com.sebxcode.vibely.data

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
actual fun rememberPhotoPicker(
    onPicked: (PickedPhoto?) -> Unit,
    onError: (String) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentOnPicked = rememberUpdatedState(onPicked)
    val currentOnError = rememberUpdatedState(onError)

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) {
            currentOnPicked.value(null)
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            try {
                val picked = withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openInputStream(uri)
                        ?: throw PhotoSelectionError("Impossible d’ouvrir la photo sélectionnée.")
                    val bytes = stream.use { input ->
                        val out = ByteArrayOutputStream()
                        val buffer = ByteArray(16 * 1024)
                        var total = 0
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            total += read
                            if (total > MAX_PICKED_PHOTO_BYTES) {
                                throw PhotoSelectionError("La photo dépasse la taille maximale de 5 Mo.")
                            }
                            out.write(buffer, 0, read)
                        }
                        out.toByteArray()
                    }
                    val mime = detectPickedMimeType(bytes)
                        ?: throw PhotoSelectionError("Format non supporté. Choisissez une image JPEG, PNG, WebP ou GIF.")
                    PickedPhoto(bytes, mime, "photo.${mime.substringAfter('/')}")
                }
                currentOnPicked.value(picked)
            } catch (e: Exception) {
                currentOnError.value((e as? PhotoSelectionError)?.message ?: "Impossible d’importer cette photo.")
            }
        }
    }

    return {
        launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
}
