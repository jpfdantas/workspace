package jpfdantas.contactpoints.phone

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityListeners
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jpfdantas.contactpoints.common.ActorContextResolver
import jpfdantas.contactpoints.common.ActorIdentity
import jpfdantas.contactpoints.common.AnonymizeContactsCommand
import jpfdantas.contactpoints.common.GoogleDataResponse
import jpfdantas.contactpoints.common.GooglePageResponse
import jpfdantas.contactpoints.common.PersonContactAnonymizer
import jpfdantas.contactpoints.common.PiiMasker
import org.slf4j.LoggerFactory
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
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "phones")
@EntityListeners(AuditingEntityListener::class)
class PhoneEntity(
    @Id
    val id: UUID,
    @Column(name = "person_id", nullable = false)
    val personId: UUID,
    @Column(name = "e164_number", nullable = false, length = 20)
    var e164Number: String,
    @Column(nullable = false, length = 32)
    var channel: String,
    @Column(nullable = false)
    var verified: Boolean = false,
    @Column(nullable = false, length = 32)
    var status: String = STATUS_ACTIVE,
    @Column(name = "anonymized_at")
    var anonymizedAt: Instant? = null,
    @Column(name = "created_by", nullable = false, length = 128)
    var createdBy: String,
    @Column(name = "actor_id", length = 128)
    var actorId: String? = null,
) {
    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: Instant = Instant.now()

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now()

    fun anonymize(identity: ActorIdentity) {
        e164Number = ANONYMIZED_NUMBER
        verified = false
        status = STATUS_ANONYMIZED
        anonymizedAt = Instant.now()
        actorId = identity.actor ?: identity.subject
    }

    override fun equals(other: Any?): Boolean = this === other || (other is PhoneEntity && id == other.id)

    override fun hashCode(): Int = id.hashCode()

    companion object {
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_ANONYMIZED = "ANONYMIZED"
        private const val ANONYMIZED_NUMBER = "+0000000000"
    }
}

interface PhoneRepository : JpaRepository<PhoneEntity, UUID> {
    fun findAllByPersonIdAndStatus(
        personId: UUID,
        status: String,
        pageable: Pageable,
    ): Page<PhoneEntity>

    fun findAllByPersonId(personId: UUID): List<PhoneEntity>
}

data class CreatePhoneRequest(
    @field:NotNull
    val personId: UUID,
    @field:NotBlank
    @field:Pattern(regexp = "^\\+[1-9]\\d{6,14}$", message = "Phone must follow E.164 format")
    val e164Number: String,
    @field:NotBlank
    @field:Pattern(regexp = "^(SMS|WHATSAPP|VOICE)$", message = "Channel must be SMS, WHATSAPP or VOICE")
    val channel: String = "SMS",
)

data class PhoneResponse(
    val id: UUID,
    val personId: UUID,
    val e164Number: String,
    val channel: String,
    val verified: Boolean,
    val status: String,
    val createdAt: Instant,
)

data class CreatePhoneInput(
    val request: CreatePhoneRequest,
    val identity: ActorIdentity,
)

data class ListPhonesInput(
    val personId: UUID,
    val pageable: Pageable,
)

@Service
class PhoneService(
    private val phoneRepository: PhoneRepository,
) : PersonContactAnonymizer {
    private val logger = LoggerFactory.getLogger(PhoneService::class.java)

    @Transactional
    fun createPhone(input: CreatePhoneInput): PhoneResponse {
        val req = input.request
        val entity =
            PhoneEntity(
                id = UUID.randomUUID(),
                personId = req.personId,
                e164Number = req.e164Number.trim(),
                channel = req.channel.uppercase(),
                createdBy = input.identity.subject,
                actorId = input.identity.actor,
            )
        val saved = phoneRepository.save(entity)
        logger.info(
            "Phone created: id={}, personId={}, phone={}",
            saved.id,
            saved.personId,
            PiiMasker.maskPhone(saved.e164Number),
        )
        return saved.toResponse()
    }

    @Transactional(readOnly = true)
    fun listByPerson(input: ListPhonesInput): Page<PhoneResponse> =
        phoneRepository
            .findAllByPersonIdAndStatus(input.personId, PhoneEntity.STATUS_ACTIVE, input.pageable)
            .map { it.toResponse() }

    @Transactional
    override fun anonymizeByPersonId(command: AnonymizeContactsCommand): Int {
        val phones =
            phoneRepository
                .findAllByPersonId(command.personId)
                .filter { it.status != PhoneEntity.STATUS_ANONYMIZED }
        phones.forEach { it.anonymize(command.identity) }
        phoneRepository.saveAll(phones)
        logger.info("Phones anonymized: personId={}, count={}", command.personId, phones.size)
        return phones.size
    }

    private fun PhoneEntity.toResponse(): PhoneResponse =
        PhoneResponse(
            id = id,
            personId = personId,
            e164Number = e164Number,
            channel = channel,
            verified = verified,
            status = status,
            createdAt = createdAt,
        )
}

@RestController
@RequestMapping("/v1/contact-points/phones")
class PhoneController(
    private val phoneService: PhoneService,
    private val actorContextResolver: ActorContextResolver,
) {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createPhone(
        @Valid @RequestBody request: CreatePhoneRequest,
    ): GoogleDataResponse<PhoneResponse> {
        val result =
            phoneService.createPhone(
                CreatePhoneInput(
                    request = request,
                    identity = actorContextResolver.currentIdentity(),
                ),
            )
        return GoogleDataResponse(data = result)
    }

    @GetMapping
    fun listPhones(
        @RequestParam personId: UUID,
        @PageableDefault(size = DEFAULT_PAGE_SIZE) pageable: Pageable,
    ): GooglePageResponse<PhoneResponse> =
        GooglePageResponse.from(
            phoneService.listByPerson(
                ListPhonesInput(
                    personId = personId,
                    pageable = pageable,
                ),
            ),
        )

    companion object {
        private const val DEFAULT_PAGE_SIZE = 20
    }
}
