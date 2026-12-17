package com.sebxcode.vibely.server.service

import com.sebxcode.vibely.api.VOICE_MAX_UPLOAD_BYTES
import com.sebxcode.vibely.api.VoiceWav
import com.sebxcode.vibely.server.exception.ValidationException

internal enum class ChatAttachmentKind(val path: String, val label: String, val mime: String, val inputLimit: Int) {
    IMAGE("image", "Photo", "image/jpeg", 5 * 1024 * 1024),
    AUDIO("audio", "Message vocal", "audio/wav", VOICE_MAX_UPLOAD_BYTES);

    fun accepts(mimeType: String): Boolean = mimeType == mime || (this == IMAGE && mimeType == "image/png")

    fun prepare(input: ByteArray): ByteArray {
        require(input.size in 1..inputLimit)
        return try {
            when (this) {
                IMAGE -> privateJpeg(input, "Image trop détaillée. Réduis sa taille avant l’envoi.")
                AUDIO -> VoiceWav.normalize(input)
            }
        } catch (_: IllegalArgumentException) {
            throw ValidationException(when (this) {
                IMAGE -> "Choisis une image JPEG ou PNG lisible, de 5 Mo maximum."
                AUDIO -> "Le message vocal doit être un fichier WAV mono d’une minute au maximum."
            })
        }
    }
}
