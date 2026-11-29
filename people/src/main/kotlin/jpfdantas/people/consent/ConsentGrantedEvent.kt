package jpfdantas.people.consent

import java.time.Instant
import java.util.UUID

data class ConsentGrantedEvent(
    val consentId: UUID,
    val personId: UUID,
    val subjectHash: String,
    val purpose: String,
    val legalBasis: String,
    val actorId: String,
    val occurredAt: Instant,
)
