package com.sebxcode.vibely.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.FilenameFilter
import java.nio.file.Files

@Composable
actual fun rememberPhotoPicker(
    onPicked: (PickedPhoto?) -> Unit,
    onError: (String) -> Unit
): () -> Unit {
    val scope = rememberCoroutineScope()
    val currentOnPicked = rememberUpdatedState(onPicked)
    val currentOnError = rememberUpdatedState(onError)

    return {
        scope.launch {
            try {
                val selected = withContext(Dispatchers.IO) {
                    val dialog = FileDialog(null as Frame?, "Importer une photo", FileDialog.LOAD)
                    dialog.filenameFilter = FilenameFilter { _, name ->
                        val ext = name.substringAfterLast('.', "").lowercase()
                        ext in setOf("jpg", "jpeg", "png", "webp", "gif")
                    }
                    dialog.isVisible = true
                    val fileName = dialog.file
                    val dir = dialog.directory
                    if (fileName == null || dir == null) null else File(dir, fileName)
                }
                if (selected == null) {
                    currentOnPicked.value(null)
                    return@launch
                }
                val bytes = withContext(Dispatchers.IO) {
                    val size = Files.size(selected.toPath())
                    if (size > MAX_PICKED_PHOTO_BYTES) {
                        throw PhotoSelectionError("La photo dépasse la taille maximale de 5 Mo.")
                    }
                    Files.readAllBytes(selected.toPath())
                }
                val mime = detectPickedMimeType(bytes)
                    ?: throw PhotoSelectionError("Format non supporté. Choisissez une image JPEG, PNG, WebP ou GIF.")
                currentOnPicked.value(PickedPhoto(bytes, mime, selected.name))
            } catch (e: Exception) {
                currentOnError.value((e as? PhotoSelectionError)?.message ?: "Impossible d’importer cette photo.")
            }
        }
    }
}
