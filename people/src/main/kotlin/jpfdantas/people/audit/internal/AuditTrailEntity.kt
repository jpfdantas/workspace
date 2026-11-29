package jpfdantas.people.audit.internal

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "audit_trail")
class AuditTrailEntity(
    @Id
    val id: UUID,
    @Column(name = "event_type", nullable = false, length = 100)
    val eventType: String,
    @Column(name = "person_id", nullable = false)
    val personId: UUID,
    @Column(name = "subject_hash", nullable = false, length = 128)
    val subjectHash: String,
    @Column(name = "actor_id", nullable = false, length = 128)
    val actorId: String,
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    val metadata: Map<String, String>,
    @Column(name = "occurred_at", nullable = false)
    val occurredAt: Instant,
) {
    override fun equals(other: Any?): Boolean = this === other || (other is AuditTrailEntity && id == other.id)

    override fun hashCode(): Int = id.hashCode()
}
