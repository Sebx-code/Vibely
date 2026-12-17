package org.example.tinder.server.service

import org.example.tinder.server.exception.ValidationException

internal enum class ChatAttachmentKind(val path: String, val label: String, val mime: String, val inputLimit: Int) {
    IMAGE("image", "Photo", "image/jpeg", 5 * 1024 * 1024);

    fun accepts(mimeType: String): Boolean = mimeType == "image/jpeg" || mimeType == "image/png"

    fun prepare(input: ByteArray): ByteArray {
        require(input.size in 1..inputLimit)
        return try {
            privateJpeg(input, "Image trop détaillée. Réduis sa taille avant l’envoi.")
        } catch (_: IllegalArgumentException) {
            throw ValidationException("Choisis une image JPEG ou PNG lisible, de 5 Mo maximum.")
        }
    }
}
