package jpfdantas.people.registration

import java.time.LocalDate
import java.util.UUID

data class RegisterPersonInput(
    val fullName: String,
    val cpf: String,
    val birthDate: LocalDate,
    val guardianPersonId: UUID? = null,
    val guardianVerified: Boolean = false,
    val initialEmail: String? = null,
    val initialPhoneE164: String? = null,
    val clientId: String = "default-client",
    val journeyType: String = "ONBOARDING",
    val channel: String = "API",
    val consentPurpose: String = "PERSONAL_DATA_PROCESSING",
    val actorId: String,
)
