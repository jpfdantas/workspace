package jpfdantas.people.consent

import java.time.Instant
import java.util.UUID

data class ConsentRevokedEvent(
    val consentId: UUID,
    val personId: UUID,
    val subjectHash: String,
    val purpose: String,
    val actorId: String,
    val occurredAt: Instant,
)
