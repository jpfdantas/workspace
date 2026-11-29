package jpfdantas.people.registration

import java.time.Instant
import java.util.UUID

data class PersonCreatedEvent(
    val personId: UUID,
    val subjectHash: String,
    val actorId: String,
    val isMinor: Boolean,
    val occurredAt: Instant,
)
