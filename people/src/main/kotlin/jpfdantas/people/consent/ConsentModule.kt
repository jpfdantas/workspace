package jpfdantas.people.consent

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import jpfdantas.people.common.ActorContextResolver
import jpfdantas.people.common.BusinessRuleViolationException
import jpfdantas.people.common.GoogleDataResponse
import jpfdantas.people.common.GooglePageResponse
import jpfdantas.people.common.PiiMasker
import jpfdantas.people.common.ResourceNotFoundException
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "consents")
class ConsentEntity(
    @Id
    val id: UUID,
    @Column(name = "person_id", nullable = false)
    val personId: UUID,
    @Column(nullable = false, length = 100)
    val purpose: String,
    @Column(name = "legal_basis", nullable = false, length = 64)
    val legalBasis: String,
    @Column(nullable = false)
    var granted: Boolean,
    @Column(name = "guardian_verified", nullable = false)
    val guardianVerified: Boolean = false,
    @Column(name = "granted_at", nullable = false)
    val grantedAt: Instant,
    @Column(name = "revoked_at")
    var revokedAt: Instant? = null,
    @Column(name = "created_by", nullable = false, length = 128)
    val createdBy: String,
) {
    fun revoke() {
        granted = false
        revokedAt = Instant.now()
    }

    override fun equals(other: Any?): Boolean = this === other || (other is ConsentEntity && id == other.id)

    override fun hashCode(): Int = id.hashCode()
}

interface ConsentRepository : JpaRepository<ConsentEntity, UUID> {
    fun findAllByPersonId(
        personId: UUID,
        pageable: Pageable,
    ): Page<ConsentEntity>

    fun findAllByPersonIdAndGrantedTrue(personId: UUID): List<ConsentEntity>
}

data class ConsentGrantedEvent(
    val consentId: UUID,
    val personId: UUID,
    val subjectHash: String,
    val purpose: String,
    val legalBasis: String,
    val actorId: String,
    val occurredAt: Instant,
)

data class ConsentRevokedEvent(
    val consentId: UUID,
    val personId: UUID,
    val subjectHash: String,
    val purpose: String,
    val actorId: String,
    val occurredAt: Instant,
)

data class GrantConsentRequest(
    @field:NotBlank
    @field:Size(max = 100)
    val purpose: String,
    @field:NotBlank
    @field:Size(max = 64)
    val legalBasis: String = "CONSENT",
    val isMinor: Boolean = false,
    val guardianVerified: Boolean = false,
)

data class ConsentResponse(
    val id: UUID,
    val personId: UUID,
    val purpose: String,
    val legalBasis: String,
    val granted: Boolean,
    val guardianVerified: Boolean,
    val grantedAt: Instant,
    val revokedAt: Instant?,
)

data class GrantConsentInput(
    val personId: UUID,
    val request: GrantConsentRequest,
    val actorId: String,
)

data class RevokeConsentInput(
    val personId: UUID,
    val consentId: UUID,
    val actorId: String,
)

data class ListConsentsInput(
    val personId: UUID,
    val pageable: Pageable,
)

@Service
class ConsentService(
    private val consentRepository: ConsentRepository,
    private val eventPublisher: ApplicationEventPublisher,
) {
    private val logger = LoggerFactory.getLogger(ConsentService::class.java)

    @Transactional
    fun grantConsent(input: GrantConsentInput): ConsentResponse {
        if (input.request.isMinor && !input.request.guardianVerified) {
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
                purpose = input.request.purpose.trim(),
                legalBasis =
                    input.request.legalBasis
                        .trim()
                        .uppercase(),
                granted = true,
                guardianVerified = input.request.guardianVerified,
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
        return saved.toResponse()
    }

    @Transactional
    fun revokeConsent(input: RevokeConsentInput): ConsentResponse {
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
        return entity.toResponse()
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
    fun listByPerson(input: ListConsentsInput): Page<ConsentResponse> =
        consentRepository.findAllByPersonId(input.personId, input.pageable).map { it.toResponse() }

    private fun ConsentEntity.toResponse(): ConsentResponse =
        ConsentResponse(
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

@RestController
@RequestMapping("/v1/people/{personId}/consents")
class ConsentController(
    private val consentService: ConsentService,
    private val actorContextResolver: ActorContextResolver,
) {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun grantConsent(
        @PathVariable personId: UUID,
        @Valid @RequestBody request: GrantConsentRequest,
    ): GoogleDataResponse<ConsentResponse> {
        val actor = actorContextResolver.currentIdentity().subject
        val response =
            consentService.grantConsent(
                GrantConsentInput(
                    personId = personId,
                    request = request,
                    actorId = actor,
                ),
            )
        return GoogleDataResponse(data = response)
    }

    @GetMapping
    fun listConsents(
        @PathVariable personId: UUID,
        @PageableDefault(size = DEFAULT_PAGE_SIZE) pageable: Pageable,
    ): GooglePageResponse<ConsentResponse> =
        GooglePageResponse.from(
            consentService.listByPerson(ListConsentsInput(personId = personId, pageable = pageable)),
        )

    @DeleteMapping("/{consentId}")
    fun revokeConsent(
        @PathVariable personId: UUID,
        @PathVariable consentId: UUID,
    ): GoogleDataResponse<ConsentResponse> =
        GoogleDataResponse(
            data =
                consentService.revokeConsent(
                    RevokeConsentInput(
                        personId = personId,
                        consentId = consentId,
                        actorId = actorContextResolver.currentIdentity().subject,
                    ),
                ),
        )

    companion object {
        private const val DEFAULT_PAGE_SIZE = 20
    }
}
