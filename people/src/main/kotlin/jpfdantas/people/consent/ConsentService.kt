package jpfdantas.people.consent

import jpfdantas.people.common.BusinessRuleViolationException
import jpfdantas.people.common.PiiMasker
import jpfdantas.people.common.ResourceNotFoundException
import jpfdantas.people.consent.internal.ConsentEntity
import jpfdantas.people.consent.internal.ConsentRepository
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.domain.Page
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

@Service
class ConsentService(
    private val consentRepository: ConsentRepository,
    private val eventPublisher: ApplicationEventPublisher,
) {
    private val logger = LoggerFactory.getLogger(ConsentService::class.java)

    @Transactional
    fun grantConsent(input: GrantConsentInput): ConsentOutput {
        if (input.isMinor && !input.guardianVerified) {
            throw BusinessRuleViolationException(
                reason = "minor_guardian_verification_required",
                message = "LGPD Art. 14 requires verified legal guardian consent for minors",
            )
        }
        val now = Instant.now()
        val entity =
            ConsentEntity(
                id = UUID.randomUUID(),
                personId = input.personId,
                purpose = input.purpose.trim(),
                legalBasis = input.legalBasis.trim().uppercase(),
                granted = true,
                guardianVerified = input.guardianVerified,
                grantedAt = now,
                createdBy = input.actorId,
            )
        val saved = consentRepository.save(entity)
        eventPublisher.publishEvent(
            ConsentGrantedEvent(
                consentId = saved.id,
                personId = saved.personId,
                subjectHash = PiiMasker.sha256Hex(saved.personId.toString()),
                purpose = saved.purpose,
                legalBasis = saved.legalBasis,
                actorId = input.actorId,
                occurredAt = now,
            ),
        )
        logger.info("Consent granted: consentId={}, personId={}, purpose={}", saved.id, saved.personId, saved.purpose)
        return saved.toOutput()
    }

    @Transactional
    fun revokeConsent(input: RevokeConsentInput): ConsentOutput {
        val entity =
            consentRepository.findById(input.consentId).orElseThrow {
                ResourceNotFoundException("Consent '${input.consentId}' not found")
            }
        if (entity.personId != input.personId) {
            throw ResourceNotFoundException("Consent '${input.consentId}' not found for person '${input.personId}'")
        }
        if (entity.granted) {
            entity.revoke()
            consentRepository.save(entity)
            eventPublisher.publishEvent(
                ConsentRevokedEvent(
                    consentId = entity.id,
                    personId = entity.personId,
                    subjectHash = PiiMasker.sha256Hex(entity.personId.toString()),
                    purpose = entity.purpose,
                    actorId = input.actorId,
                    occurredAt = Instant.now(),
                ),
            )
        }
        return entity.toOutput()
    }

    @Transactional
    fun revokeAllForPerson(
        personId: UUID,
        actorId: String,
    ): Int {
        val active = consentRepository.findAllByPersonIdAndGrantedTrue(personId)
        val now = Instant.now()
        active.forEach { consent ->
            consent.revoke()
            eventPublisher.publishEvent(
                ConsentRevokedEvent(
                    consentId = consent.id,
                    personId = consent.personId,
                    subjectHash = PiiMasker.sha256Hex(consent.personId.toString()),
                    purpose = consent.purpose,
                    actorId = actorId,
                    occurredAt = now,
                ),
            )
        }
        consentRepository.saveAll(active)
        return active.size
    }

    @Transactional(readOnly = true)
    fun listByPerson(input: ListConsentsInput): Page<ConsentOutput> =
        consentRepository.findAllByPersonId(input.personId, input.pageable).map { it.toOutput() }

    private fun ConsentEntity.toOutput(): ConsentOutput =
        ConsentOutput(
            id = id,
            personId = personId,
            purpose = purpose,
            legalBasis = legalBasis,
            granted = granted,
            guardianVerified = guardianVerified,
            grantedAt = grantedAt,
            revokedAt = revokedAt,
        )
}
