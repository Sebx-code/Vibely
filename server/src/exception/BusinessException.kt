package com.sebxcode.vibely.server.exception

open class BusinessException(val status: Int, val code: String, message: String) : RuntimeException(message)
class ValidationException(message: String) : BusinessException(400, "bad_request", message)
class UnauthorizedException : BusinessException(401, "unauthorized", "Authentification requise.")
class ForbiddenException(message: String) : BusinessException(403, "forbidden", message)
class ResourceNotFoundException(message: String) : BusinessException(404, "not_found", message)
class ConflictException(message: String, code: String = "conflict") : BusinessException(409, code, message)
class ExternalServiceException(message: String) : BusinessException(503, "unavailable", message)
class TooManyRequestsException : BusinessException(429, "rate_limited", "Veuillez réessayer dans une minute.")
