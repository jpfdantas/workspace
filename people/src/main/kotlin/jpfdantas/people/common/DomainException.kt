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
