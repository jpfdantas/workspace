package jpfdantas.people.registration.internal

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Past
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.time.LocalDate
import java.util.UUID

data class CreatePersonRequest(
    @field:NotBlank
    @field:Size(max = 200)
    val fullName: String,
    @field:NotBlank
    @field:Pattern(regexp = "^\\d{3}\\.?\\d{3}\\.?\\d{3}-?\\d{2}$", message = "CPF must contain 11 digits")
    val cpf: String,
    @field:NotNull
    @field:Past
    val birthDate: LocalDate,
    val guardianPersonId: UUID? = null,
    val guardianVerified: Boolean = false,
    @field:Email
    val initialEmail: String? = null,
    @field:Pattern(regexp = "^\\+[1-9]\\d{6,14}$")
    val initialPhoneE164: String? = null,
    val clientId: String = "default-client",
    val journeyType: String = "ONBOARDING",
    val channel: String = "API",
    val consentPurpose: String = "PERSONAL_DATA_PROCESSING",
)
