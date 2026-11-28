package jpfdantas.contactpoints.common

import org.springframework.http.HttpStatus

/**
 * Base exception for domain and business-rule failures translated by [GlobalExceptionHandler].
 */
open class DomainException(
    val httpStatus: HttpStatus,
    val reason: String,
    override val message: String,
) : RuntimeException(message)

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
