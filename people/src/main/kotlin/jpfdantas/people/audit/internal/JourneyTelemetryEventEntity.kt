package jpfdantas.people.audit.internal

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "journey_telemetry_events")
class JourneyTelemetryEventEntity(
    @Id
    val id: UUID,
    @Column(name = "person_id", nullable = false)
    val personId: UUID,
    @Column(name = "client_id", nullable = false, length = 100)
    val clientId: String,
    @Column(name = "journey_type", nullable = false, length = 64)
    val journeyType: String,
    @Column(nullable = false, length = 64)
    val channel: String,
    @Column(name = "variant_name", nullable = false, length = 64)
    val variantName: String,
    @Column(name = "execution_mode", nullable = false, length = 64)
    val executionMode: String,
    @Column(name = "duration_ms", nullable = false)
    val durationMs: Long,
    @Column(nullable = false, length = 32)
    val outcome: String,
    @Column(name = "occurred_at", nullable = false)
    val occurredAt: Instant,
) {
    override fun equals(other: Any?): Boolean =
        this === other || (other is JourneyTelemetryEventEntity && id == other.id)

    override fun hashCode(): Int = id.hashCode()
}
