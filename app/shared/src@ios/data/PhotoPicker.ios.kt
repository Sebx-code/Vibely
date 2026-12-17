package com.sebxcode.vibely.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.UIKit.UIApplication
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.darwin.NSObject
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun rememberPhotoPicker(
    onPicked: (PickedPhoto?) -> Unit,
    onError: (String) -> Unit
): () -> Unit {
    val currentOnPicked = rememberUpdatedState(onPicked)
    val currentOnError = rememberUpdatedState(onError)

    val delegate = remember {
        object : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
            override fun imagePickerController(
                picker: UIImagePickerController,
                didFinishPickingMediaWithInfo: Map<Any?, *>
            ) {
                picker.dismissViewControllerAnimated(true, completion = null)
                val image = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
                if (image == null) {
                    currentOnError.value("Impossible de lire l’image sélectionnée.")
                    return
                }
                var data: NSData? = UIImageJPEGRepresentation(image, 0.88)
                if (data != null && data.length.toInt() > MAX_PICKED_PHOTO_BYTES) {
                    data = UIImageJPEGRepresentation(image, 0.65)
                }
                if (data == null || data.length.toInt() == 0) {
                    currentOnError.value("Impossible de convertir la photo.")
                    return
                }
                if (data.length.toInt() > MAX_PICKED_PHOTO_BYTES) {
                    currentOnError.value("La photo dépasse la taille maximale de 5 Mo.")
                    return
                }
                val bytes = ByteArray(data.length.toInt())
                bytes.usePinned { pinned ->
                    memcpy(pinned.addressOf(0), data.bytes, data.length)
                }
                currentOnPicked.value(PickedPhoto(bytes, "image/jpeg", "photo.jpg"))
            }

            override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
                picker.dismissViewControllerAnimated(true, completion = null)
                currentOnPicked.value(null)
            }
        }
    }

    return {
        val root = UIApplication.sharedApplication.keyWindow?.rootViewController
        if (root == null) {
            currentOnError.value("Sélecteur de photos indisponible.")
        } else {
            val picker = UIImagePickerController()
            picker.sourceType = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypePhotoLibrary
            picker.delegate = delegate
            root.presentViewController(picker, animated = true, completion = null)
        }
    }
}
