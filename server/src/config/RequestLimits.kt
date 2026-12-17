package com.sebxcode.vibely.server.config

import io.ktor.server.application.*
import com.sebxcode.vibely.server.exception.TooManyRequestsException

/** One bounded, process-local window. Uses the socket peer, never a forwarded header. */
internal class RequestWindow(private val limit: Int, private val now: () -> Long = System::nanoTime) {
    private var start = now()
    private val counts = HashMap<String, Int>()
    @Synchronized fun accept(peer: String): Boolean {
        val time = now()
        if (time - start >= 60_000_000_000L) { counts.clear(); start = time }
        if (peer !in counts && counts.size >= 16_384) return false
        val count = counts[peer] ?: 0
        if (count >= limit) return false
        counts[peer] = count + 1
        return true
    }
}

fun Application.configureRequestLimits() {
    val window = RequestWindow(600)
    install(createApplicationPlugin("RequestBudget") {
        onCall { call -> if (!window.accept(call.request.local.remoteHost)) throw TooManyRequestsException() }
    })
}
