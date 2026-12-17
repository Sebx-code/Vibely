package com.sebxcode.vibely.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.uikit.LocalUIViewController
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeMPEG4Movie
import platform.darwin.NSObject
import platform.posix.fclose
import platform.posix.ferror
import platform.posix.fopen
import platform.posix.fread

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun rememberVideoPicker(onResult: (ByteArray?) -> Unit): () -> Unit {
    val controller = LocalUIViewController.current
    val currentOnResult = rememberUpdatedState(onResult)
    val scope = rememberCoroutineScope()
    val delegate = remember(scope) {
        VideoPickerDelegate { url ->
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                val bytes = try {
                    withContext(Dispatchers.Default) { url?.readImportedMp4() }
                } finally {
                    url?.let { NSFileManager.defaultManager.removeItemAtURL(it, error = null) }
                }
                currentOnResult.value(bytes)
            }
        }
    }

    DisposableEffect(delegate) {
        onDispose { delegate.dismissPicker() }
    }

    return {
        if (delegate.picker == null) {
            var presenter = controller
            while (true) {
                presenter = presenter.presentedViewController ?: break
            }
            val picker = UIDocumentPickerViewController(
                forOpeningContentTypes = listOf(UTTypeMPEG4Movie),
                asCopy = true,
            )
            delegate.picker = picker
            picker.delegate = delegate
            presenter.presentViewController(picker, animated = true, completion = null)
        }
    }
}

private class VideoPickerDelegate(
    private val onPicked: (NSURL?) -> Unit,
) : NSObject(), UIDocumentPickerDelegateProtocol {
    var picker: UIDocumentPickerViewController? = null

    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) {
        picker = null
        onPicked(didPickDocumentsAtURLs.singleOrNull() as? NSURL)
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        picker = null
        onPicked(null)
    }

    fun dismissPicker() {
        picker?.delegate = null
        picker?.dismissViewControllerAnimated(false, completion = null)
        picker = null
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSURL.readImportedMp4(): ByteArray? {
    val path = path ?: return null
    val file = fopen(path, "rb") ?: return null
    val buffer = ByteArray(MAX_PICKED_VIDEO_BYTES + 1)
    val read = try {
        val count = buffer.usePinned { pinned ->
            fread(pinned.addressOf(0), 1uL, buffer.size.toULong(), file).toInt()
        }
        if (ferror(file) != 0) return null
        count
    } finally {
        fclose(file)
    }
    if (read > MAX_PICKED_VIDEO_BYTES) return null
    return buffer.copyOf(read).takeIf(::isPickedMp4)
}
