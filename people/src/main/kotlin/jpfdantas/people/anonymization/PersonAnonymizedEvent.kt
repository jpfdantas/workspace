package jpfdantas.people.anonymization

import java.time.Instant
import java.util.UUID

data class PersonAnonymizedEvent(
    val requestId: UUID,
    val personId: UUID,
    val subjectHash: String,
    val actorId: String,
    val contactPointsPropagated: Boolean,
    val occurredAt: Instant,
)
