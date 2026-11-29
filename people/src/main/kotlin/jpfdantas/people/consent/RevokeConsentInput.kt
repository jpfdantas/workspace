package jpfdantas.people.consent

import java.util.UUID

data class RevokeConsentInput(
    val personId: UUID,
    val consentId: UUID,
    val actorId: String,
)
