package jpfdantas.people.common

import org.springframework.http.HttpStatus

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
