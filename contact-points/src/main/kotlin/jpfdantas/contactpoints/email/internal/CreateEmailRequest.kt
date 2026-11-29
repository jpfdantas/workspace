package jpfdantas.contactpoints.email.internal

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.util.UUID

data class CreateEmailRequest(
    @field:NotNull
    val personId: UUID,
    @field:NotBlank
    @field:Email(message = "Email must follow RFC 5322 format")
    @field:Size(max = 254)
    val emailAddress: String,
)
