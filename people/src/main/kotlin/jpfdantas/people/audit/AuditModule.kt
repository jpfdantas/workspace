package jpfdantas.people.audit

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import jpfdantas.people.anonymization.PersonAnonymizedEvent
import jpfdantas.people.common.GooglePageResponse
import jpfdantas.people.consent.ConsentGrantedEvent
import jpfdantas.people.consent.ConsentRevokedEvent
import jpfdantas.people.journey.JourneyTelemetryEvent
import jpfdantas.people.registration.PersonCreatedEvent
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.web.PageableDefault
import org.springframework.modulith.events.ApplicationModuleListener
import org.springframework.stereotype.Component
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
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

interface AuditTrailRepository : JpaRepository<AuditTrailEntity, UUID> {
    fun findAllByPersonIdOrderByOccurredAtDesc(
        personId: UUID,
        pageable: Pageable,
    ): Page<AuditTrailEntity>
}

interface JourneyTelemetryEventRepository : JpaRepository<JourneyTelemetryEventEntity, UUID>

/**
 * Transactional Outbox listeners (Spring Modulith) persisting strictly pseudonymized audit & A/B telemetry (ADR-006).
 */
@Component
class AuditEventListener(
    private val auditTrailRepository: AuditTrailRepository,
    private val telemetryRepository: JourneyTelemetryEventRepository,
) {
    @ApplicationModuleListener
    fun onPersonCreated(event: PersonCreatedEvent) {
        auditTrailRepository.save(
            AuditTrailEntity(
                id = UUID.randomUUID(),
                eventType = "PERSON_CREATED",
                personId = event.personId,
                subjectHash = event.subjectHash,
                actorId = event.actorId,
                metadata = mapOf("isMinor" to event.isMinor.toString()),
                occurredAt = event.occurredAt,
            ),
        )
    }

    @ApplicationModuleListener
    fun onConsentGranted(event: ConsentGrantedEvent) {
        auditTrailRepository.save(
            AuditTrailEntity(
                id = UUID.randomUUID(),
                eventType = "CONSENT_GRANTED",
                personId = event.personId,
                subjectHash = event.subjectHash,
                actorId = event.actorId,
                metadata =
                    mapOf(
                        "consentId" to event.consentId.toString(),
                        "purpose" to event.purpose,
                        "legalBasis" to event.legalBasis,
                    ),
                occurredAt = event.occurredAt,
            ),
        )
    }

    @ApplicationModuleListener
    fun onConsentRevoked(event: ConsentRevokedEvent) {
        auditTrailRepository.save(
            AuditTrailEntity(
                id = UUID.randomUUID(),
                eventType = "CONSENT_REVOKED",
                personId = event.personId,
                subjectHash = event.subjectHash,
                actorId = event.actorId,
                metadata =
                    mapOf(
                        "consentId" to event.consentId.toString(),
                        "purpose" to event.purpose,
                    ),
                occurredAt = event.occurredAt,
            ),
        )
    }

    @ApplicationModuleListener
    fun onPersonAnonymized(event: PersonAnonymizedEvent) {
        auditTrailRepository.save(
            AuditTrailEntity(
                id = UUID.randomUUID(),
                eventType = "PERSON_ANONYMIZED",
                personId = event.personId,
                subjectHash = event.subjectHash,
                actorId = event.actorId,
                metadata =
                    mapOf(
                        "requestId" to event.requestId.toString(),
                        "contactPointsPropagated" to event.contactPointsPropagated.toString(),
                    ),
                occurredAt = event.occurredAt,
            ),
        )
    }

    @ApplicationModuleListener
    fun onJourneyTelemetry(event: JourneyTelemetryEvent) {
        telemetryRepository.save(
            JourneyTelemetryEventEntity(
                id = UUID.randomUUID(),
                personId = event.personId,
                clientId = event.clientId,
                journeyType = event.journeyType,
                channel = event.channel,
                variantName = event.variantName,
                executionMode = event.executionMode,
                durationMs = event.durationMs,
                outcome = event.outcome,
                occurredAt = event.occurredAt,
            ),
        )
    }
}

data class AuditTrailResponse(
    val id: UUID,
    val eventType: String,
    val personId: UUID,
    val subjectHash: String,
    val actorId: String,
    val metadata: Map<String, String>,
    val occurredAt: Instant,
)

@RestController
@RequestMapping("/v1/people/{personId}/audit")
class AuditQueryController(
    private val auditTrailRepository: AuditTrailRepository,
) {
    @GetMapping
    fun listAuditTrail(
        @PathVariable personId: UUID,
        @PageableDefault(size = DEFAULT_PAGE_SIZE) pageable: Pageable,
    ): GooglePageResponse<AuditTrailResponse> =
        GooglePageResponse.from(
            auditTrailRepository.findAllByPersonIdOrderByOccurredAtDesc(personId, pageable).map {
                AuditTrailResponse(
                    id = it.id,
                    eventType = it.eventType,
                    personId = it.personId,
                    subjectHash = it.subjectHash,
                    actorId = it.actorId,
                    metadata = it.metadata,
                    occurredAt = it.occurredAt,
                )
            },
        )

    companion object {
        private const val DEFAULT_PAGE_SIZE = 20
    }
}
