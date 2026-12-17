package com.sebxcode.vibely.server.service

import kotlinx.coroutines.CancellationException
import com.sebxcode.vibely.server.exception.ExternalServiceException

class HealthService(private val probe: suspend () -> Unit) {
    suspend fun check() {
        try { probe() } catch (e: CancellationException) { throw e }
        catch (_: Exception) { throw ExternalServiceException("Firebase connection failed") }
    }
}
