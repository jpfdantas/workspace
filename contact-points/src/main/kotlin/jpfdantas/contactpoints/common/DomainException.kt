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
