package com.sebxcode.vibely.server.config

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.*
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.response.respond
import java.util.concurrent.CompletionException
import java.util.concurrent.ExecutionException
import kotlinx.coroutines.CancellationException
import com.sebxcode.vibely.server.dto.ApiError
import com.sebxcode.vibely.server.exception.BusinessException
import com.sebxcode.vibely.server.exception.ConflictException
import com.sebxcode.vibely.server.exception.ExternalServiceException
import com.sebxcode.vibely.server.exception.ForbiddenException
import com.sebxcode.vibely.server.exception.ResourceNotFoundException
import com.sebxcode.vibely.server.exception.ValidationException

fun Application.configureStatusPages() {
    install(StatusPages) {
        exception<Exception> { call, error ->
            var cause: Throwable = error
            while (cause is ExecutionException || cause is CompletionException) cause = cause.cause ?: break
            if (cause is CancellationException) throw cause
            val failure = when (cause) {
                is BusinessException -> cause
                is BadRequestException, is IllegalArgumentException -> ValidationException("Requête invalide.")
                is SecurityException -> ForbiddenException("Accès interdit.")
                is NoSuchElementException -> ResourceNotFoundException("Ressource introuvable.")
                is IllegalStateException -> ConflictException("Action incompatible avec l’état actuel.")
                is com.google.api.gax.rpc.UnavailableException -> ExternalServiceException("Service temporairement indisponible.")
                else -> BusinessException(500, "internal_error", "Une erreur interne est survenue.")
            }
            if (failure.status >= 500) call.application.environment.log.error("Request failed ({})", cause.javaClass.simpleName)
            call.respond(HttpStatusCode.fromValue(failure.status), ApiError(failure.code, failure.message.orEmpty()))
        }
        status(HttpStatusCode.NotFound) { call, status -> call.respond(status, ApiError("not_found", "Ressource introuvable.")) }
    }
}
