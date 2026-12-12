package org.example.tinder.server.dto

import kotlinx.serialization.Serializable

@Serializable
data class PhotoResponse(
    val id: String,
    val storagePath: String,
    val displayOrder: Int,
    val isPrimary: Boolean
)
