package com.sebxcode.vibely.server.repository

import com.sebxcode.vibely.server.models.SwipeDirection

data class SwipeState(
    val accountsExist: Boolean,
    val accountsVisible: Boolean,
    val blocked: Boolean,
    val previousDirection: String?,
    val reciprocalDirection: String?,
    val matchStatus: String?
)

data class RecordedSwipe(val id: String, val matchId: String?)

fun interface SwipeTransaction {
    suspend fun record(uid: String, target: String, direction: SwipeDirection, shouldMatch: (SwipeState) -> Boolean): RecordedSwipe
}
