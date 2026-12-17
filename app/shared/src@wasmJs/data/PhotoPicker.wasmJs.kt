package com.sebxcode.vibely.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@OptIn(ExperimentalWasmJsInterop::class)
private fun openBrowserImagePicker(
    maxBytes: Int,
    onBase64: (String, String) -> Unit,
    onError: (String) -> Unit
): Unit = js(
    """{
        const input = document.createElement('input');
        input.type = 'file';
        input.accept = 'image/jpeg,image/png,image/webp,image/gif';
        input.onchange = () => {
            const file = input.files && input.files[0];
            if (!file) return;
            if (file.size > maxBytes) {
                onError('La photo dépasse la taille maximale de 5 Mo.');
                return;
            }
            const reader = new FileReader();
            reader.onload = () => {
                const bytes = new Uint8Array(reader.result);
                let binary = '';
                const chunk = 8192;
                for (let i = 0; i < bytes.length; i += chunk) {
                    binary += String.fromCharCode.apply(null, bytes.subarray(i, i + chunk));
                }
                onBase64(btoa(binary), file.name || 'photo.jpg');
            };
            reader.onerror = () => onError('Impossible de lire le fichier sélectionné.');
            reader.readAsArrayBuffer(file);
        };
        input.click();
    }"""
)

@OptIn(ExperimentalEncodingApi::class)
@Composable
actual fun rememberPhotoPicker(
    onPicked: (PickedPhoto?) -> Unit,
    onError: (String) -> Unit
): () -> Unit {
    val currentOnPicked = rememberUpdatedState(onPicked)
    val currentOnError = rememberUpdatedState(onError)

    return {
        openBrowserImagePicker(
            MAX_PICKED_PHOTO_BYTES,
            { base64, fileName ->
                try {
                    val bytes = Base64.decode(base64)
                    val mime = detectPickedMimeType(bytes)
                        ?: throw PhotoSelectionError("Format non supporté. Choisissez une image JPEG, PNG, WebP ou GIF.")
                    currentOnPicked.value(PickedPhoto(bytes, mime, fileName))
                } catch (e: Exception) {
                    currentOnError.value((e as? PhotoSelectionError)?.message ?: "Impossible d’importer cette photo.")
                }
            },
            { message -> currentOnError.value(message) }
        )
    }
}
