package jpfdantas.people.anonymization

import java.time.Instant
import java.util.UUID

data class AnonymizationOutput(
    val requestId: UUID,
    val personId: UUID,
    val status: String,
    val contactPointsPropagated: Boolean,
    val revokedConsents: Int,
    val requestedAt: Instant,
    val completedAt: Instant?,
)
