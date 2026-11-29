package jpfdantas.people.journey

import java.time.Instant
import java.util.UUID

/**
 * Domain event published via Spring Modulith Outbox for A/B analytics without any PII (ADR-019).
 */
data class JourneyTelemetryEvent(
    val personId: UUID,
    val clientId: String,
    val journeyType: String,
    val channel: String,
    val variantName: String,
    val executionMode: String,
    val durationMs: Long,
    val outcome: String,
    val occurredAt: Instant,
)
