package jpfdantas.people.registration

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityListeners
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.validation.Valid
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Past
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import jpfdantas.people.client.ContactPointsClient
import jpfdantas.people.client.SyncContactsInput
import jpfdantas.people.common.ActorContextResolver
import jpfdantas.people.common.BusinessRuleViolationException
import jpfdantas.people.common.GoogleDataResponse
import jpfdantas.people.common.GooglePageResponse
import jpfdantas.people.common.PiiMasker
import jpfdantas.people.common.ResourceNotFoundException
import jpfdantas.people.consent.ConsentService
import jpfdantas.people.consent.GrantConsentInput
import jpfdantas.people.consent.GrantConsentRequest
import jpfdantas.people.journey.JourneyEvaluationInput
import jpfdantas.people.journey.JourneyService
import jpfdantas.people.journey.JourneyTelemetryEvent
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneOffset
import java.util.UUID

@Entity
@Table(name = "people")
@EntityListeners(AuditingEntityListener::class)
class PersonEntity(
    @Id
    val id: UUID,
    @Column(name = "full_name", nullable = false, length = 200)
    var fullName: String,
    @Column(name = "cpf_hash", nullable = false, unique = true, length = 128)
    var cpfHash: String,
    @Column(name = "birth_date", nullable = false)
    var birthDate: LocalDate,
    @Column(name = "is_minor", nullable = false)
    var isMinor: Boolean = false,
    @Column(name = "guardian_person_id")
    var guardianPersonId: UUID? = null,
    @Column(nullable = false, length = 32)
    var status: String = STATUS_ACTIVE,
    @Column(name = "anonymized_at")
    var anonymizedAt: Instant? = null,
    @Column(name = "created_by", nullable = false, length = 128)
    var createdBy: String,
    @Column(name = "updated_by", nullable = false, length = 128)
    var updatedBy: String,
) {
    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: Instant = Instant.now()

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now()

    fun anonymize(actorId: String) {
        fullName = ANONYMIZED_NAME
        cpfHash = PiiMasker.sha256Hex("ANON:$id")
        birthDate = ANONYMIZED_BIRTH_DATE
        guardianPersonId = null
        status = STATUS_ANONYMIZED
        anonymizedAt = Instant.now()
        updatedBy = actorId
    }

    override fun equals(other: Any?): Boolean = this === other || (other is PersonEntity && id == other.id)

    override fun hashCode(): Int = id.hashCode()

    companion object {
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_ANONYMIZED = "ANONYMIZED"
        private const val ANONYMIZED_NAME = "ANONYMIZED"
        private val ANONYMIZED_BIRTH_DATE = LocalDate.of(1900, 1, 1)
    }
}

interface PersonRepository : JpaRepository<PersonEntity, UUID> {
    fun existsByCpfHash(cpfHash: String): Boolean
}

data class PersonCreatedEvent(
    val personId: UUID,
    val subjectHash: String,
    val actorId: String,
    val isMinor: Boolean,
    val occurredAt: Instant,
)

data class CreatePersonRequest(
    @field:NotBlank
    @field:Size(max = 200)
    val fullName: String,
    @field:NotBlank
    @field:Pattern(regexp = "^\\d{3}\\.?\\d{3}\\.?\\d{3}-?\\d{2}$", message = "CPF must contain 11 digits")
    val cpf: String,
    @field:NotNull
    @field:Past
    val birthDate: LocalDate,
    val guardianPersonId: UUID? = null,
    val guardianVerified: Boolean = false,
    @field:Email
    val initialEmail: String? = null,
    @field:Pattern(regexp = "^\\+[1-9]\\d{6,14}$")
    val initialPhoneE164: String? = null,
    val clientId: String = "default-client",
    val journeyType: String = "ONBOARDING",
    val channel: String = "API",
    val consentPurpose: String = "PERSONAL_DATA_PROCESSING",
)

data class PersonResponse(
    val id: UUID,
    val fullName: String,
    val cpfHash: String,
    val birthDate: LocalDate,
    val isMinor: Boolean,
    val guardianPersonId: UUID?,
    val status: String,
    val journeyVariant: String? = null,
    val journeyMode: String? = null,
    val journeySteps: List<String> = emptyList(),
    val contactsSynced: Boolean? = null,
    val createdAt: Instant,
)

data class RegisterPersonInput(
    val request: CreatePersonRequest,
    val actorId: String,
)

data class AnonymizePersonCommand(
    val personId: UUID,
    val actorId: String,
)

@Service
class PersonRegistrationService(
    private val personRepository: PersonRepository,
    private val journeyService: JourneyService,
    private val contactPointsClient: ContactPointsClient,
    private val consentService: ConsentService,
    private val eventPublisher: ApplicationEventPublisher,
) {
    private val logger = LoggerFactory.getLogger(PersonRegistrationService::class.java)

    @Transactional
    fun registerPerson(input: RegisterPersonInput): PersonResponse {
        val startedAtMs = System.currentTimeMillis()
        val req = input.request
        val cpfDigits = req.cpf.filter { it.isDigit() }
        val cpfHash = PiiMasker.sha256Hex(cpfDigits)
        validateUniqueness(cpfHash, req.cpf)

        val isMinor = Period.between(req.birthDate, LocalDate.now(ZoneOffset.UTC)).years < ADULT_AGE_YEARS
        validateMinorGuardian(isMinor, req.guardianPersonId)

        val decision =
            journeyService.evaluateJourney(
                JourneyEvaluationInput(
                    clientId = req.clientId,
                    journeyType = req.journeyType,
                    channel = req.channel,
                ),
            )
        val person = persistPerson(req, cpfHash, isMinor, input.actorId)
        consentService.grantConsent(
            GrantConsentInput(
                personId = person.id,
                request =
                    GrantConsentRequest(
                        purpose = req.consentPurpose,
                        legalBasis = "CONSENT",
                        isMinor = isMinor,
                        guardianVerified = req.guardianVerified || !isMinor,
                    ),
                actorId = input.actorId,
            ),
        )
        val contactsSynced =
            if (decision.plan.enrichContactPoints) {
                contactPointsClient
                    .syncInitialContacts(
                        SyncContactsInput(
                            personId = person.id,
                            email = req.initialEmail,
                            phoneE164 = req.initialPhoneE164,
                        ),
                    ).synced
            } else {
                false
            }
        publishDomainEvents(person, input.actorId, decision.plan, req, System.currentTimeMillis() - startedAtMs)
        logger.info(
            "Person registered: id={}, maskedCpf={}, variant={}, contactsSynced={}",
            person.id,
            PiiMasker.maskCpf(req.cpf),
            decision.plan.variantName,
            contactsSynced,
        )
        return person.toResponse(
            journeyVariant = decision.plan.variantName,
            journeyMode = decision.plan.mode,
            journeySteps = decision.steps,
            contactsSynced = contactsSynced,
        )
    }

    @Transactional(readOnly = true)
    fun findById(personId: UUID): PersonResponse =
        personRepository
            .findById(personId)
            .orElseThrow { ResourceNotFoundException("Person '$personId' not found") }
            .toResponse()

    @Transactional(readOnly = true)
    fun listPeople(pageable: Pageable): Page<PersonResponse> =
        personRepository.findAll(pageable).map { it.toResponse() }

    @Transactional
    fun markAnonymized(command: AnonymizePersonCommand): PersonEntity {
        val person =
            personRepository
                .findById(command.personId)
                .orElseThrow { ResourceNotFoundException("Person '${command.personId}' not found") }
        person.anonymize(command.actorId)
        return personRepository.save(person)
    }

    private fun validateUniqueness(
        cpfHash: String,
        rawCpf: String,
    ) {
        if (personRepository.existsByCpfHash(cpfHash)) {
            logger.warn("Duplicate registration attempt for maskedCpf={}", PiiMasker.maskCpf(rawCpf))
            throw BusinessRuleViolationException(
                reason = "duplicate_person_cpf",
                message = "A person with the provided CPF is already registered",
            )
        }
    }

    private fun validateMinorGuardian(
        isMinor: Boolean,
        guardianPersonId: UUID?,
    ) {
        if (!isMinor) {
            return
        }
        val guardianId =
            guardianPersonId
                ?: throw BusinessRuleViolationException(
                    reason = "guardian_required_for_minor",
                    message = "LGPD Art. 14 requires a legal guardian personId for minors",
                )
        val guardian =
            personRepository.findById(guardianId).orElseThrow {
                BusinessRuleViolationException(
                    reason = "guardian_not_found",
                    message = "Referenced guardian '$guardianId' does not exist",
                )
            }
        if (guardian.isMinor || guardian.status != PersonEntity.STATUS_ACTIVE) {
            throw BusinessRuleViolationException(
                reason = "invalid_guardian",
                message = "Legal guardian must be an active adult",
            )
        }
    }

    private fun persistPerson(
        req: CreatePersonRequest,
        cpfHash: String,
        isMinor: Boolean,
        actorId: String,
    ): PersonEntity =
        personRepository.save(
            PersonEntity(
                id = UUID.randomUUID(),
                fullName = req.fullName.trim(),
                cpfHash = cpfHash,
                birthDate = req.birthDate,
                isMinor = isMinor,
                guardianPersonId = req.guardianPersonId,
                createdBy = actorId,
                updatedBy = actorId,
            ),
        )

    private fun publishDomainEvents(
        person: PersonEntity,
        actorId: String,
        plan: jpfdantas.people.journey.JourneyExecutionPlan,
        req: CreatePersonRequest,
        durationMs: Long,
    ) {
        val now = Instant.now()
        eventPublisher.publishEvent(
            PersonCreatedEvent(
                personId = person.id,
                subjectHash = person.cpfHash,
                actorId = actorId,
                isMinor = person.isMinor,
                occurredAt = now,
            ),
        )
        eventPublisher.publishEvent(
            JourneyTelemetryEvent(
                personId = person.id,
                clientId = req.clientId,
                journeyType = req.journeyType,
                channel = req.channel,
                variantName = plan.variantName,
                executionMode = plan.mode,
                durationMs = durationMs,
                outcome = "SUCCESS",
                occurredAt = now,
            ),
        )
    }

    private fun PersonEntity.toResponse(
        journeyVariant: String? = null,
        journeyMode: String? = null,
        journeySteps: List<String> = emptyList(),
        contactsSynced: Boolean? = null,
    ): PersonResponse =
        PersonResponse(
            id = id,
            fullName = fullName,
            cpfHash = cpfHash,
            birthDate = birthDate,
            isMinor = isMinor,
            guardianPersonId = guardianPersonId,
            status = status,
            journeyVariant = journeyVariant,
            journeyMode = journeyMode,
            journeySteps = journeySteps,
            contactsSynced = contactsSynced,
            createdAt = createdAt,
        )

    companion object {
        private const val ADULT_AGE_YEARS = 18
    }
}

@RestController
@RequestMapping("/v1/people")
class PersonController(
    private val registrationService: PersonRegistrationService,
    private val actorContextResolver: ActorContextResolver,
) {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun registerPerson(
        @Valid @RequestBody request: CreatePersonRequest,
    ): GoogleDataResponse<PersonResponse> {
        val actor = actorContextResolver.currentIdentity().subject
        val response = registrationService.registerPerson(RegisterPersonInput(request = request, actorId = actor))
        return GoogleDataResponse(data = response)
    }

    @GetMapping("/{personId}")
    fun getPerson(
        @PathVariable personId: UUID,
    ): GoogleDataResponse<PersonResponse> = GoogleDataResponse(data = registrationService.findById(personId))

    @GetMapping
    fun listPeople(
        @PageableDefault(size = DEFAULT_PAGE_SIZE) pageable: Pageable,
    ): GooglePageResponse<PersonResponse> = GooglePageResponse.from(registrationService.listPeople(pageable))

    companion object {
        private const val DEFAULT_PAGE_SIZE = 20
    }
}
