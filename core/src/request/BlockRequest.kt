package org.example.tinder.server.request

import kotlinx.serialization.Serializable

@Serializable
data class BlockRequest(
    val blockedId: String
)
