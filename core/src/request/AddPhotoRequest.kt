package org.example.tinder.server.request

import kotlinx.serialization.Serializable

@Serializable
data class AddPhotoRequest(
    val storagePath: String,
    val displayOrder: Int = 0,
    val isPrimary: Boolean = false
)
