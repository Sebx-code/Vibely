package com.sebxcode.vibely.data

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal actual fun rememberAccountExportSaver(
    onResult: (AccountExportResult) -> Unit,
): (ByteArray) -> Unit {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val resultCallback by rememberUpdatedState(onResult)
    var pending by remember { mutableStateOf<ByteArray?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val bytes = pending
        pending = null
        if (uri == null || bytes == null) {
            resultCallback(AccountExportResult.CANCELLED)
        } else {
            scope.launch {
                val result = try {
                    withContext(Dispatchers.IO) {
                        checkNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
                    }
                    AccountExportResult.SAVED
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    AccountExportResult.FAILED
                }
                resultCallback(result)
            }
        }
    }
    return { bytes ->
        pending = bytes
        try {
            picker.launch(ACCOUNT_EXPORT_FILENAME)
        } catch (_: ActivityNotFoundException) {
            pending = null
            resultCallback(AccountExportResult.FAILED)
        }
    }
}
