package jpfdantas.people.common

import org.springframework.http.HttpStatus

class BusinessRuleViolationException(
    reason: String,
    message: String,
) : DomainException(
        httpStatus = HttpStatus.UNPROCESSABLE_CONTENT,
        reason = reason,
        message = message,
    )
