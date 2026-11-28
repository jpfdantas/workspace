package jpfdantas.people.anonymization

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import jpfdantas.people.client.ContactPointsClient
import jpfdantas.people.common.ActorContextResolver
import jpfdantas.people.common.GoogleDataResponse
import jpfdantas.people.common.PiiMasker
import jpfdantas.people.consent.ConsentService
import jpfdantas.people.registration.AnonymizePersonCommand
import jpfdantas.people.registration.PersonRegistrationService
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "anonymization_requests")
class AnonymizationRequestEntity(
    @Id
    val id: UUID,
    @Column(name = "person_id", nullable = false)
    val personId: UUID,
    @Column(name = "subject_hash", nullable = false, length = 128)
    val subjectHash: String,
    @Column(nullable = false, length = 32)
    var status: String,
    @Column(name = "contact_points_propagated", nullable = false)
    var contactPointsPropagated: Boolean,
    @Column(name = "requested_at", nullable = false)
    val requestedAt: Instant,
    @Column(name = "completed_at")
    var completedAt: Instant? = null,
    @Column(name = "requested_by", nullable = false, length = 128)
    val requestedBy: String,
) {
    override fun equals(other: Any?): Boolean =
        this === other || (other is AnonymizationRequestEntity && id == other.id)

    override fun hashCode(): Int = id.hashCode()

    companion object {
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_PENDING_PROPAGATION = "PENDING_PROPAGATION"
    }
}

interface AnonymizationRequestRepository : JpaRepository<AnonymizationRequestEntity, UUID>

data class PersonAnonymizedEvent(
    val requestId: UUID,
    val personId: UUID,
    val subjectHash: String,
    val actorId: String,
    val contactPointsPropagated: Boolean,
    val occurredAt: Instant,
)

data class AnonymizePersonInput(
    val personId: UUID,
    val actorId: String,
)

data class AnonymizationResponse(
    val requestId: UUID,
    val personId: UUID,
    val status: String,
    val contactPointsPropagated: Boolean,
    val revokedConsents: Int,
    val requestedAt: Instant,
    val completedAt: Instant?,
)

/**
 * Executes LGPD Art. 18 right to erasure/anonymization and propagates it to `contact-points` (ADR-006).
 */
@Service
class AnonymizationService(
    private val registrationService: PersonRegistrationService,
    private val consentService: ConsentService,
    private val contactPointsClient: ContactPointsClient,
    private val anonymizationRepository: AnonymizationRequestRepository,
    private val eventPublisher: ApplicationEventPublisher,
) {
    private val logger = LoggerFactory.getLogger(AnonymizationService::class.java)

    @Transactional
    fun anonymizePerson(input: AnonymizePersonInput): AnonymizationResponse {
        val now = Instant.now()
        val subjectHash = PiiMasker.sha256Hex("ANON:${input.personId}")
        registrationService.markAnonymized(
            AnonymizePersonCommand(personId = input.personId, actorId = input.actorId),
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
        return AnonymizationResponse(
            requestId = requestEntity.id,
            personId = requestEntity.personId,
            status = requestEntity.status,
            contactPointsPropagated = requestEntity.contactPointsPropagated,
            revokedConsents = revokedConsents,
            requestedAt = requestEntity.requestedAt,
            completedAt = requestEntity.completedAt,
        )
    }
}

@RestController
@RequestMapping("/v1/people/{personId}/anonymize")
class AnonymizationController(
    private val anonymizationService: AnonymizationService,
    private val actorContextResolver: ActorContextResolver,
) {
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun anonymizePerson(
        @PathVariable personId: UUID,
    ): GoogleDataResponse<AnonymizationResponse> =
        GoogleDataResponse(
            data =
                anonymizationService.anonymizePerson(
                    AnonymizePersonInput(
                        personId = personId,
                        actorId = actorContextResolver.currentIdentity().subject,
                    ),
                ),
        )
}
