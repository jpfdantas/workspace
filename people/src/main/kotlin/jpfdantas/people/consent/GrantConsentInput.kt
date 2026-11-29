package jpfdantas.people.consent

import java.util.UUID

data class GrantConsentInput(
    val personId: UUID,
    val purpose: String,
    val legalBasis: String = "CONSENT",
    val isMinor: Boolean = false,
    val guardianVerified: Boolean = false,
    val actorId: String,
)
