package jpfdantas.people.audit.internal

import java.time.Instant
import java.util.UUID

data class AuditTrailResponse(
    val id: UUID,
    val eventType: String,
    val personId: UUID,
    val subjectHash: String,
    val actorId: String,
    val metadata: Map<String, String>,
    val occurredAt: Instant,
)
