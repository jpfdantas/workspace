package jpfdantas.contactpoints.phone.internal

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import java.util.UUID

data class CreatePhoneRequest(
    @field:NotNull
    val personId: UUID,
    @field:NotBlank
    @field:Pattern(regexp = "^\\+[1-9]\\d{6,14}$", message = "Phone must follow E.164 format")
    val e164Number: String,
    @field:NotBlank
    @field:Pattern(regexp = "^(SMS|WHATSAPP|VOICE)$", message = "Channel must be SMS, WHATSAPP or VOICE")
    val channel: String = "SMS",
)
