package org.example.tinder.server.service

import kotlinx.coroutines.CancellationException
import org.example.tinder.server.exception.ExternalServiceException

class HealthService(private val probe: suspend () -> Unit) {
    suspend fun check() {
        try { probe() } catch (e: CancellationException) { throw e }
        catch (_: Exception) { throw ExternalServiceException("Firebase connection failed") }
    }
}
