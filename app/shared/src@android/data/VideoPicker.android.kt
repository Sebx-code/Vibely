package com.sebxcode.vibely.data

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

@Composable
actual fun rememberVideoPicker(onResult: (ByteArray?) -> Unit): () -> Unit {
    val resolver = LocalContext.current.contentResolver
    val currentOnResult = rememberUpdatedState(onResult)
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            currentOnResult.value(null)
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val bytes = try {
                withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)?.use { it.readPickedMp4() }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            }
            currentOnResult.value(bytes)
        }
    }
    return { launcher.launch(arrayOf("video/mp4")) }
}

private fun InputStream.readPickedMp4(): ByteArray? {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        if (output.size() + count > MAX_PICKED_VIDEO_BYTES) return null
        output.write(buffer, 0, count)
    }
    return output.toByteArray().takeIf(::isPickedMp4)
}
