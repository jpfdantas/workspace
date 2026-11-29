package jpfdantas.contactpoints.common

import org.springframework.http.HttpStatus

class ResourceNotFoundException(
    message: String,
) : DomainException(
        httpStatus = HttpStatus.NOT_FOUND,
        reason = "resource_not_found",
        message = message,
    )
