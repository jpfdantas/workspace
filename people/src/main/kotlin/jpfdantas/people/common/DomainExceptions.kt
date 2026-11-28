package jpfdantas.people.common

import org.springframework.http.HttpStatus

/**
 * Base exception for domain and integration failures translated by [GlobalExceptionHandler].
 */
open class DomainException(
    val httpStatus: HttpStatus,
    val reason: String,
    override val message: String,
    override val cause: Throwable? = null,
) : RuntimeException(message, cause)

class ResourceNotFoundException(
    message: String,
) : DomainException(
        httpStatus = HttpStatus.NOT_FOUND,
        reason = "resource_not_found",
        message = message,
    )

class BusinessRuleViolationException(
    reason: String,
    message: String,
) : DomainException(
        httpStatus = HttpStatus.UNPROCESSABLE_CONTENT,
        reason = reason,
        message = message,
    )

class DownstreamServiceException(
    reason: String,
    message: String,
    cause: Throwable? = null,
) : DomainException(
        httpStatus = HttpStatus.BAD_GATEWAY,
        reason = reason,
        message = message,
        cause = cause,
    )
