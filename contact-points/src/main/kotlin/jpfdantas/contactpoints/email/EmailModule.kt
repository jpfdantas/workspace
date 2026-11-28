package jpfdantas.contactpoints.email

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityListeners
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.validation.Valid
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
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
@Table(name = "emails")
@EntityListeners(AuditingEntityListener::class)
class EmailEntity(
    @Id
    val id: UUID,
    @Column(name = "person_id", nullable = false)
    val personId: UUID,
    @Column(name = "email_address", nullable = false, length = 254)
    var emailAddress: String,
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
        emailAddress = "anonymized-$id@anonymized.invalid"
        verified = false
        status = STATUS_ANONYMIZED
        anonymizedAt = Instant.now()
        actorId = identity.actor ?: identity.subject
    }

    override fun equals(other: Any?): Boolean = this === other || (other is EmailEntity && id == other.id)

    override fun hashCode(): Int = id.hashCode()

    companion object {
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_ANONYMIZED = "ANONYMIZED"
    }
}

interface EmailRepository : JpaRepository<EmailEntity, UUID> {
    fun findAllByPersonIdAndStatus(
        personId: UUID,
        status: String,
        pageable: Pageable,
    ): Page<EmailEntity>

    fun findAllByPersonId(personId: UUID): List<EmailEntity>
}

data class CreateEmailRequest(
    @field:NotNull
    val personId: UUID,
    @field:NotBlank
    @field:Email(message = "Email must follow RFC 5322 format")
    @field:Size(max = 254)
    val emailAddress: String,
)

data class EmailResponse(
    val id: UUID,
    val personId: UUID,
    val emailAddress: String,
    val verified: Boolean,
    val status: String,
    val createdAt: Instant,
)

data class CreateEmailInput(
    val request: CreateEmailRequest,
    val identity: ActorIdentity,
)

data class ListEmailsInput(
    val personId: UUID,
    val pageable: Pageable,
)

@Service
class EmailService(
    private val emailRepository: EmailRepository,
) : PersonContactAnonymizer {
    private val logger = LoggerFactory.getLogger(EmailService::class.java)

    @Transactional
    fun createEmail(input: CreateEmailInput): EmailResponse {
        val req = input.request
        val normalized = req.emailAddress.trim().lowercase()
        val entity =
            EmailEntity(
                id = UUID.randomUUID(),
                personId = req.personId,
                emailAddress = normalized,
                createdBy = input.identity.subject,
                actorId = input.identity.actor,
            )
        val saved = emailRepository.save(entity)
        logger.info(
            "Email created: id={}, personId={}, email={}",
            saved.id,
            saved.personId,
            PiiMasker.maskEmail(saved.emailAddress),
        )
        return saved.toResponse()
    }

    @Transactional(readOnly = true)
    fun listByPerson(input: ListEmailsInput): Page<EmailResponse> =
        emailRepository
            .findAllByPersonIdAndStatus(input.personId, EmailEntity.STATUS_ACTIVE, input.pageable)
            .map { it.toResponse() }

    @Transactional
    override fun anonymizeByPersonId(command: AnonymizeContactsCommand): Int {
        val emails =
            emailRepository
                .findAllByPersonId(command.personId)
                .filter { it.status != EmailEntity.STATUS_ANONYMIZED }
        emails.forEach { it.anonymize(command.identity) }
        emailRepository.saveAll(emails)
        logger.info("Emails anonymized: personId={}, count={}", command.personId, emails.size)
        return emails.size
    }

    private fun EmailEntity.toResponse(): EmailResponse =
        EmailResponse(
            id = id,
            personId = personId,
            emailAddress = emailAddress,
            verified = verified,
            status = status,
            createdAt = createdAt,
        )
}

@RestController
@RequestMapping("/v1/contact-points/emails")
class EmailController(
    private val emailService: EmailService,
    private val actorContextResolver: ActorContextResolver,
) {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createEmail(
        @Valid @RequestBody request: CreateEmailRequest,
    ): GoogleDataResponse<EmailResponse> {
        val result =
            emailService.createEmail(
                CreateEmailInput(
                    request = request,
                    identity = actorContextResolver.currentIdentity(),
                ),
            )
        return GoogleDataResponse(data = result)
    }

    @GetMapping
    fun listEmails(
        @RequestParam personId: UUID,
        @PageableDefault(size = DEFAULT_PAGE_SIZE) pageable: Pageable,
    ): GooglePageResponse<EmailResponse> =
        GooglePageResponse.from(
            emailService.listByPerson(
                ListEmailsInput(
                    personId = personId,
                    pageable = pageable,
                ),
            ),
        )

    companion object {
        private const val DEFAULT_PAGE_SIZE = 20
    }
}
