package com.sebxcode.vibely.server.plugins

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.response.*
import com.sebxcode.vibely.api.ApiError
import java.util.concurrent.ExecutionException
import java.util.concurrent.CompletionException

fun Application.configureStatusPages() {
    install(StatusPages) {
        exception<com.sebxcode.vibely.server.exception.BusinessException> { call, error ->
            call.respond(HttpStatusCode.fromValue(error.status), ApiError(error.code, error.message.orEmpty()))
        }
        exception<io.ktor.server.plugins.BadRequestException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ApiError("bad_request", "Requête invalide."))
        }
        exception<IllegalArgumentException> { call, cause ->
            call.respond(
                HttpStatusCode.BadRequest,
                ApiError("bad_request", cause.message ?: "Invalid request")
            )
        }

        exception<IllegalStateException> { call, cause ->
            call.respond(
                HttpStatusCode.Conflict,
                ApiError("conflict", cause.message ?: "Conflict")
            )
        }

        exception<NoSuchElementException> { call, cause ->
            call.respond(
                HttpStatusCode.NotFound,
                ApiError("not_found", cause.message ?: "Resource not found")
            )
        }

        exception<SecurityException> { call, cause ->
            call.respond(
                HttpStatusCode.Forbidden,
                ApiError("forbidden", cause.message ?: "Access denied")
            )
        }

        exception<Throwable> { call, cause ->
            var underlying=cause
            while((underlying is ExecutionException || underlying is CompletionException) && underlying.cause!=null) underlying=underlying.cause!!
            val status=when(underlying) {
                is IllegalArgumentException -> HttpStatusCode.BadRequest
                is NoSuchElementException -> HttpStatusCode.NotFound
                is SecurityException -> HttpStatusCode.Forbidden
                is IllegalStateException -> HttpStatusCode.Conflict
                else -> HttpStatusCode.InternalServerError
            }
            if(status==HttpStatusCode.InternalServerError) call.application.environment.log.error("Unhandled exception",cause)
            call.respond(status,ApiError(if(status.value<500) "invalid_operation" else "internal_error",
                if(status.value<500) underlying.message ?: "Invalid operation" else "An internal error occurred"))
        }
    }
}
