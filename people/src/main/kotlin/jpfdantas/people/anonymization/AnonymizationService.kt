package jpfdantas.people.anonymization

import jpfdantas.people.anonymization.internal.AnonymizationReconciliationWorker
import jpfdantas.people.anonymization.internal.AnonymizationRequestEntity
import jpfdantas.people.anonymization.internal.AnonymizationRequestRepository
import jpfdantas.people.client.ContactPointsClient
import jpfdantas.people.common.PiiMasker
import jpfdantas.people.consent.ConsentService
import jpfdantas.people.registration.PersonRegistrationService
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID
import jpfdantas.people.registration.AnonymizePersonInput as RegistrationAnonymizeInput

/**
 * Executes LGPD Art. 18 right to erasure/anonymization and propagates it to `contact-points` (ADR-006).
 */
@Service
class AnonymizationService(
    private val registrationService: PersonRegistrationService,
    private val consentService: ConsentService,
    private val contactPointsClient: ContactPointsClient,
    private val anonymizationRepository: AnonymizationRequestRepository,
    private val reconciliationWorker: AnonymizationReconciliationWorker,
    private val eventPublisher: ApplicationEventPublisher,
) {
    private val logger = LoggerFactory.getLogger(AnonymizationService::class.java)

    @Transactional
    fun anonymizePerson(input: AnonymizePersonInput): AnonymizationOutput {
        val now = Instant.now()
        val subjectHash = PiiMasker.sha256Hex("ANON:${input.personId}")
        registrationService.markAnonymized(
            RegistrationAnonymizeInput(personId = input.personId, actorId = input.actorId),
        )
        val revokedConsents = consentService.revokeAllForPerson(input.personId, input.actorId)
        val propagated = contactPointsClient.propagateAnonymization(input.personId)
        val status =
            if (propagated) {
                AnonymizationRequestEntity.STATUS_COMPLETED
            } else {
                AnonymizationRequestEntity.STATUS_PENDING_PROPAGATION
            }
        val requestEntity =
            anonymizationRepository.save(
                AnonymizationRequestEntity(
                    id = UUID.randomUUID(),
                    personId = input.personId,
                    subjectHash = subjectHash,
                    status = status,
                    contactPointsPropagated = propagated,
                    requestedAt = now,
                    completedAt = if (propagated) Instant.now() else null,
                    requestedBy = input.actorId,
                ),
            )
        eventPublisher.publishEvent(
            PersonAnonymizedEvent(
                requestId = requestEntity.id,
                personId = input.personId,
                subjectHash = subjectHash,
                actorId = input.actorId,
                contactPointsPropagated = propagated,
                occurredAt = now,
            ),
        )
        logger.info(
            "LGPD anonymization processed: personId={}, status={}, contactPointsPropagated={}",
            input.personId,
            status,
            propagated,
        )
        return AnonymizationOutput(
            requestId = requestEntity.id,
            personId = requestEntity.personId,
            status = requestEntity.status,
            contactPointsPropagated = requestEntity.contactPointsPropagated,
            revokedConsents = revokedConsents,
            requestedAt = requestEntity.requestedAt,
            completedAt = requestEntity.completedAt,
        )
    }

    fun reconcilePendingPropagations(): Int = reconciliationWorker.reconcilePendingPropagations()
}
