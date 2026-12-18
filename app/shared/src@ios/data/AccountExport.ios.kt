package com.sebxcode.vibely.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.uikit.LocalUIViewController
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.create
import platform.Foundation.writeToURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.darwin.NSObject

@OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)
@Composable
internal actual fun rememberAccountExportSaver(
    onResult: (AccountExportResult) -> Unit,
): (ByteArray) -> Unit {
    val controller = LocalUIViewController.current
    val scope = rememberCoroutineScope()
    val resultCallback by rememberUpdatedState(onResult)
    val delegate = remember { ExportPickerDelegate { resultCallback(it) } }
    DisposableEffect(delegate) {
        onDispose { delegate.dispose() }
    }

    return { bytes ->
        scope.launch {
            val directory = NSTemporaryDirectory().trimEnd('/') + "/vibely-export-${NSUUID().UUIDString}"
            val files = NSFileManager.defaultManager
            val url = NSURL.fileURLWithPath("$directory/$ACCOUNT_EXPORT_FILENAME")
            var presented = false
            try {
                val written = withContext(Dispatchers.Default) {
                    files.createDirectoryAtPath(directory, false, attributes = null, error = null) &&
                        bytes.usePinned { pinned ->
                            NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
                                .writeToURL(url, atomically = true)
                        }
                }
                if (written) {
                    var presenter = controller
                    while (true) {
                        presenter = presenter.presentedViewController ?: break
                    }
                    val picker = UIDocumentPickerViewController(forExportingURLs = listOf(url), asCopy = true)
                    delegate.picker = picker
                    delegate.directory = directory
                    picker.delegate = delegate
                    presenter.presentViewController(picker, animated = true, completion = null)
                    presented = true
                } else {
                    resultCallback(AccountExportResult.FAILED)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                resultCallback(AccountExportResult.FAILED)
            } finally {
                if (!presented) files.removeItemAtPath(directory, error = null)
            }
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private class ExportPickerDelegate(
    private val onResult: (AccountExportResult) -> Unit,
) : NSObject(), UIDocumentPickerDelegateProtocol {
    var picker: UIDocumentPickerViewController? = null
    var directory: String? = null

    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        finish(if (didPickDocumentsAtURLs.isEmpty()) AccountExportResult.CANCELLED else AccountExportResult.SAVED)
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        finish(AccountExportResult.CANCELLED)
    }

    private fun finish(result: AccountExportResult) {
        picker = null
        dispose()
        onResult(result)
    }

    fun dispose() {
        picker?.delegate = null
        picker?.dismissViewControllerAnimated(false, completion = null)
        picker = null
        directory?.let { NSFileManager.defaultManager.removeItemAtPath(it, error = null) }
        directory = null
    }
}
