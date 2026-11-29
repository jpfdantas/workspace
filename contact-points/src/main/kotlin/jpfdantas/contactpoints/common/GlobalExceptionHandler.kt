package jpfdantas.contactpoints.common

import jakarta.validation.ConstraintViolationException
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.core.AuthenticationException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

/**
 * Global exception handler returning Google JSON Style Guide payloads without leaking stacktraces or PII.
 */
@RestControllerAdvice
class GlobalExceptionHandler {
    private val logger = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)

    @ExceptionHandler(DomainException::class)
    fun handleDomainException(ex: DomainException): ResponseEntity<GoogleErrorResponse> {
        logger.warn("Domain error handled: reason={}, status={}", ex.reason, ex.httpStatus.value())
        return buildResponse(
            status = ex.httpStatus,
            body =
                GoogleErrorResponse.ErrorBody(
                    code = ex.httpStatus.value(),
                    message = ex.message,
                    status = ex.httpStatus.name,
                    errors =
                        listOf(
                            GoogleErrorResponse.ErrorBody.FieldErrorDetail(
                                domain = DOMAIN,
                                reason = ex.reason,
                                message = ex.message,
                            ),
                        ),
                ),
        )
    }

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidation(ex: MethodArgumentNotValidException): ResponseEntity<GoogleErrorResponse> {
        val details =
            ex.bindingResult.fieldErrors.map { fieldError ->
                GoogleErrorResponse.ErrorBody.FieldErrorDetail(
                    domain = DOMAIN,
                    reason = "invalid_${fieldError.field}",
                    message = fieldError.defaultMessage ?: "Invalid value",
                )
            }
        return buildResponse(
            status = HttpStatus.BAD_REQUEST,
            body =
                GoogleErrorResponse.ErrorBody(
                    code = HttpStatus.BAD_REQUEST.value(),
                    message = "Request validation failed",
                    status = HttpStatus.BAD_REQUEST.name,
                    errors = details,
                ),
        )
    }

    @ExceptionHandler(ConstraintViolationException::class)
    fun handleConstraintViolation(ex: ConstraintViolationException): ResponseEntity<GoogleErrorResponse> {
        val details =
            ex.constraintViolations.map { violation ->
                GoogleErrorResponse.ErrorBody.FieldErrorDetail(
                    domain = DOMAIN,
                    reason = "constraint_violation",
                    message = violation.message,
                )
            }
        return buildResponse(
            status = HttpStatus.BAD_REQUEST,
            body =
                GoogleErrorResponse.ErrorBody(
                    code = HttpStatus.BAD_REQUEST.value(),
                    message = "Constraint validation failed",
                    status = HttpStatus.BAD_REQUEST.name,
                    errors = details,
                ),
        )
    }

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun handleUnreadableMessage(): ResponseEntity<GoogleErrorResponse> =
        buildResponse(
            status = HttpStatus.BAD_REQUEST,
            body =
                GoogleErrorResponse.ErrorBody(
                    code = HttpStatus.BAD_REQUEST.value(),
                    message = "Malformed request payload",
                    status = HttpStatus.BAD_REQUEST.name,
                ),
        )

    @ExceptionHandler(AuthenticationException::class)
    fun handleAuthentication(): ResponseEntity<GoogleErrorResponse> =
        buildResponse(
            status = HttpStatus.UNAUTHORIZED,
            body =
                GoogleErrorResponse.ErrorBody(
                    code = HttpStatus.UNAUTHORIZED.value(),
                    message = "Authentication required",
                    status = HttpStatus.UNAUTHORIZED.name,
                ),
        )

    @ExceptionHandler(AccessDeniedException::class)
    fun handleAccessDenied(): ResponseEntity<GoogleErrorResponse> =
        buildResponse(
            status = HttpStatus.FORBIDDEN,
            body =
                GoogleErrorResponse.ErrorBody(
                    code = HttpStatus.FORBIDDEN.value(),
                    message = "Insufficient permissions",
                    status = HttpStatus.FORBIDDEN.name,
                ),
        )

    @ExceptionHandler(Exception::class)
    fun handleUnexpected(ex: Exception): ResponseEntity<GoogleErrorResponse> {
        logger.error("Unexpected error type={}", ex::class.simpleName)
        return buildResponse(
            status = HttpStatus.INTERNAL_SERVER_ERROR,
            body =
                GoogleErrorResponse.ErrorBody(
                    code = HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    message = "Internal server error",
                    status = HttpStatus.INTERNAL_SERVER_ERROR.name,
                ),
        )
    }

    private fun buildResponse(
        status: HttpStatus,
        body: GoogleErrorResponse.ErrorBody,
    ): ResponseEntity<GoogleErrorResponse> = ResponseEntity.status(status).body(GoogleErrorResponse(error = body))

    companion object {
        private const val DOMAIN = "contact-points"
    }
}
