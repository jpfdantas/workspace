package jpfdantas.people.consent.internal

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class GrantConsentRequest(
    @field:NotBlank
    @field:Size(max = 100)
    val purpose: String,
    @field:NotBlank
    @field:Size(max = 64)
    val legalBasis: String = "CONSENT",
    val isMinor: Boolean = false,
    val guardianVerified: Boolean = false,
)
