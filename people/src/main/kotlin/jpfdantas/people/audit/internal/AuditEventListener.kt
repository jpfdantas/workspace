package jpfdantas.people.audit.internal

import jpfdantas.people.anonymization.PersonAnonymizedEvent
import jpfdantas.people.consent.ConsentGrantedEvent
import jpfdantas.people.consent.ConsentRevokedEvent
import jpfdantas.people.journey.JourneyTelemetryEvent
import jpfdantas.people.registration.PersonCreatedEvent
import org.springframework.modulith.events.ApplicationModuleListener
import org.springframework.stereotype.Component
import java.util.UUID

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
