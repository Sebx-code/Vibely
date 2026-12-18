package com.sebxcode.vibely.data

import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpMethod
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.io.IOException

// One retry for safe reads only. The outbox owns retries of idempotent messages.
internal suspend fun <T> recoverRead(
    method: HttpMethod,
    current: () -> Boolean,
    temporary: (T) -> Boolean,
    pause: suspend () -> Unit = { delay(750) },
    send: suspend () -> T
): T {
    if (method != HttpMethod.Get) return send()
    try {
        val response = send()
        if (!temporary(response)) return response
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (e !is IOException && e !is HttpRequestTimeoutException) throw e
    }
    pause()
    if (!current()) throw ApiFailure(401, "Session expirée / Session expired")
    return send()
}
