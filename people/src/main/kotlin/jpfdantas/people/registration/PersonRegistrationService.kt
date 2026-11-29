package jpfdantas.people.registration

import jpfdantas.people.client.ContactPointsClient
import jpfdantas.people.client.SyncContactsInput
import jpfdantas.people.common.BusinessRuleViolationException
import jpfdantas.people.common.PiiMasker
import jpfdantas.people.common.ResourceNotFoundException
import jpfdantas.people.consent.ConsentService
import jpfdantas.people.consent.GrantConsentInput
import jpfdantas.people.journey.JourneyDecisionOutput
import jpfdantas.people.journey.JourneyEvaluationInput
import jpfdantas.people.journey.JourneyService
import jpfdantas.people.journey.JourneyTelemetryEvent
import jpfdantas.people.registration.internal.PersonEntity
import jpfdantas.people.registration.internal.PersonRepository
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneOffset
import java.util.UUID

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
    fun registerPerson(input: RegisterPersonInput): PersonOutput {
        val startedAtMs = System.currentTimeMillis()
        val cpfDigits = input.cpf.filter { it.isDigit() }
        val cpfHash = PiiMasker.sha256Hex(cpfDigits)
        validateUniqueness(cpfHash, input.cpf)

        val isMinor = Period.between(input.birthDate, LocalDate.now(ZoneOffset.UTC)).years < ADULT_AGE_YEARS
        validateMinorGuardian(isMinor, input.guardianPersonId)

        val decision =
            journeyService.evaluateJourney(
                JourneyEvaluationInput(
                    clientId = input.clientId,
                    journeyType = input.journeyType,
                    channel = input.channel,
                ),
            )
        val person = persistPerson(input, cpfHash, isMinor)
        consentService.grantConsent(
            GrantConsentInput(
                personId = person.id,
                purpose = input.consentPurpose,
                legalBasis = "CONSENT",
                isMinor = isMinor,
                guardianVerified = input.guardianVerified || !isMinor,
                actorId = input.actorId,
            ),
        )
        val contactsSynced =
            if (decision.plan.enrichContactPoints) {
                contactPointsClient
                    .syncInitialContacts(
                        SyncContactsInput(
                            personId = person.id,
                            email = input.initialEmail,
                            phoneE164 = input.initialPhoneE164,
                        ),
                    ).synced
            } else {
                false
            }
        publishDomainEvents(person, input, decision.plan, System.currentTimeMillis() - startedAtMs)
        logger.info(
            "Person registered: id={}, maskedCpf={}, variant={}, contactsSynced={}",
            person.id,
            PiiMasker.maskCpf(input.cpf),
            decision.plan.variantName,
            contactsSynced,
        )
        return person.toOutput(
            journeyVariant = decision.plan.variantName,
            journeyMode = decision.plan.mode,
            journeySteps = decision.steps,
            contactsSynced = contactsSynced,
        )
    }

    @Transactional(readOnly = true)
    fun findById(personId: UUID): PersonOutput =
        personRepository
            .findById(personId)
            .orElseThrow { ResourceNotFoundException("Person '$personId' not found") }
            .toOutput()

    @Transactional(readOnly = true)
    fun listPeople(pageable: Pageable): Page<PersonOutput> = personRepository.findAll(pageable).map { it.toOutput() }

    @Transactional
    fun markAnonymized(input: AnonymizePersonInput): PersonOutput {
        val person =
            personRepository
                .findById(input.personId)
                .orElseThrow { ResourceNotFoundException("Person '${input.personId}' not found") }
        person.anonymize(input.actorId)
        return personRepository.save(person).toOutput()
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
        input: RegisterPersonInput,
        cpfHash: String,
        isMinor: Boolean,
    ): PersonEntity =
        personRepository.save(
            PersonEntity(
                id = UUID.randomUUID(),
                fullName = input.fullName.trim(),
                cpfHash = cpfHash,
                birthDate = input.birthDate,
                isMinor = isMinor,
                guardianPersonId = input.guardianPersonId,
                createdBy = input.actorId,
                updatedBy = input.actorId,
            ),
        )

    private fun publishDomainEvents(
        person: PersonEntity,
        input: RegisterPersonInput,
        plan: JourneyDecisionOutput.ExecutionPlan,
        durationMs: Long,
    ) {
        val now = Instant.now()
        eventPublisher.publishEvent(
            PersonCreatedEvent(
                personId = person.id,
                subjectHash = person.cpfHash,
                actorId = input.actorId,
                isMinor = person.isMinor,
                occurredAt = now,
            ),
        )
        eventPublisher.publishEvent(
            JourneyTelemetryEvent(
                personId = person.id,
                clientId = input.clientId,
                journeyType = input.journeyType,
                channel = input.channel,
                variantName = plan.variantName,
                executionMode = plan.mode,
                durationMs = durationMs,
                outcome = "SUCCESS",
                occurredAt = now,
            ),
        )
    }

    private fun PersonEntity.toOutput(
        journeyVariant: String? = null,
        journeyMode: String? = null,
        journeySteps: List<String> = emptyList(),
        contactsSynced: Boolean? = null,
    ): PersonOutput =
        PersonOutput(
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
