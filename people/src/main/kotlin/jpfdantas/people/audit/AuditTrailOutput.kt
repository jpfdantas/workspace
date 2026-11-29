package jpfdantas.people.audit

import java.time.Instant
import java.util.UUID

data class AuditTrailOutput(
    val id: UUID,
    val eventType: String,
    val personId: UUID,
    val subjectHash: String,
    val actorId: String,
    val metadata: Map<String, String>,
    val occurredAt: Instant,
)
