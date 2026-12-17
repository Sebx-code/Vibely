package com.sebxcode.vibely.server.request

import java.net.URI
import java.time.LocalDate
import com.sebxcode.vibely.server.exception.BusinessException
import com.sebxcode.vibely.server.exception.ValidationException

const val MAX_PHOTO_BYTES = 5 * 1024 * 1024

private fun valid(condition: Boolean, message: String) {
    if (!condition) throw ValidationException(message)
}

fun documentId(value: String?): String {
    return value?.takeIf { it.isNotBlank() && it.length <= 128 && '/' !in it && it !in listOf(".", "..") }
        ?: throw ValidationException("Identifiant invalide.")
}

private fun preferences(name: String?, bio: String?, gender: String?, genders: List<String>?, min: Int?, max: Int?,
                        radius: Int?, latitude: Double?, longitude: Double?) {
    valid(name == null || name.isNotBlank() && name.length <= 100, "Prénom invalide.")
    valid(bio == null || bio.length <= 500, "Biographie trop longue.")
    valid(gender == null || gender.length <= 80, "Genre invalide.")
    valid(genders == null || genders.size <= 20 && genders.all { it.isNotBlank() && it.length <= 80 }, "Préférences invalides.")
    valid((min == null || min >= 18) && (max == null || max >= 18) && (min == null || max == null || max >= min), "Tranche d’âge invalide.")
    valid(radius == null || radius > 0, "Distance invalide.")
    valid(latitude == null || latitude in -90.0..90.0, "Latitude invalide.")
    valid(longitude == null || longitude in -180.0..180.0, "Longitude invalide.")
}

fun CreateUserRequest.validate() {
    preferences(displayName, bio, gender, interestedIn, minAge, maxAge, maxDistanceKm, latitude, longitude)
    valid(runCatching { LocalDate.parse(birthDate) }.isSuccess, "Date de naissance invalide.")
}

fun UpdateUserRequest.validate() =
    preferences(displayName, bio, gender, interestedIn, minAge, maxAge, maxDistanceKm, latitude, longitude)

fun validateInterests(values: List<String>) =
    valid(values.size <= 20 && values.all { it.isNotBlank() && it.length <= 80 }, "Centres d’intérêt invalides.")

fun AddPhotoRequest.validate() {
    val uri = runCatching { URI(storagePath) }.getOrNull()
    valid(storagePath.length <= 2048 && uri?.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null, "Lien HTTPS requis.")
    valid(displayOrder in 0..100, "Ordre de photo invalide.")
}

fun photoOrder(value: String?): Int = if (value == null) 0 else
    value.toIntOrNull()?.takeIf { it in 0..100 } ?: throw ValidationException("Ordre de photo invalide.")

fun primaryFlag(value: String?): Boolean = if (value == null) false else
    value.toBooleanStrictOrNull() ?: throw ValidationException("Indicateur de photo principale invalide.")

fun validatePhotoBytes(bytes: ByteArray) {
    valid(bytes.isNotEmpty(), "Image vide.")
    if (bytes.size > MAX_PHOTO_BYTES) throw BusinessException(413, "payload_too_large", "La photo dépasse 5 Mo.")
}

fun SwipeRequest.validate() {
    documentId(toUserId)
    valid(direction in setOf("LIKE", "DISLIKE", "SUPER_LIKE"), "Direction inconnue.")
}

fun BlockRequest.validate() { documentId(blockedId) }
fun ReportRequest.validate() {
    documentId(reportedId)
    valid(reason.isNotBlank() && reason.length <= 100 && (details?.length ?: 0) <= 1000, "Signalement invalide.")
}

fun SendMessageRequest.validate() {
    valid(content.isNotBlank() && content.length <= 2000, "Le message doit contenir 1 à 2000 caractères.")
    valid(messageType == "TEXT", "Seuls les messages texte sont pris en charge.")
    valid(clientMessageId?.matches(Regex("[A-Za-z0-9_-]{1,100}")) != false, "Identifiant de message invalide.")
}

fun HelpRequest.validate() = valid(question.trim().length in 3..500, "Question de 3 à 500 caractères requise.")
fun RecommendationRequest.validate() {
    HelpRequest(question).validate()
    validateDiscovery(cursor, null)
}
fun validateDiscovery(cursor: String?, interest: String?) {
    cursor?.let(::documentId)
    valid(interest == null || interest.length <= 80, "Centre d’intérêt invalide.")
}
