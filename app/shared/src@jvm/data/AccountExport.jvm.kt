package com.sebxcode.vibely.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

@Composable
internal actual fun rememberAccountExportSaver(
    onResult: (AccountExportResult) -> Unit,
): (ByteArray) -> Unit {
    val scope = rememberCoroutineScope()
    val resultCallback by rememberUpdatedState(onResult)
    return { bytes ->
        scope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    val dialog = FileDialog(null as Frame?, "Vibely", FileDialog.SAVE)
                    val destination = try {
                        dialog.file = ACCOUNT_EXPORT_FILENAME
                        dialog.isVisible = true
                        dialog.file?.let { File(dialog.directory, it) }
                    } finally {
                        dialog.dispose()
                    }
                    if (destination == null) AccountExportResult.CANCELLED
                    else {
                        destination.writeBytes(bytes)
                        AccountExportResult.SAVED
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                AccountExportResult.FAILED
            }
            resultCallback(result)
        }
    }
}
