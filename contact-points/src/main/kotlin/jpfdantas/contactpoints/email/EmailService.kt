package jpfdantas.contactpoints.email

import jpfdantas.contactpoints.common.AnonymizeContactsInput
import jpfdantas.contactpoints.common.PersonContactAnonymizer
import jpfdantas.contactpoints.common.PiiMasker
import jpfdantas.contactpoints.email.internal.EmailEntity
import jpfdantas.contactpoints.email.internal.EmailRepository
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Page
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class EmailService(
    private val emailRepository: EmailRepository,
) : PersonContactAnonymizer {
    private val logger = LoggerFactory.getLogger(EmailService::class.java)

    @Transactional
    fun createEmail(input: CreateEmailInput): EmailOutput {
        val normalized = input.emailAddress.trim().lowercase()
        val entity =
            EmailEntity(
                id = UUID.randomUUID(),
                personId = input.personId,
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
        return saved.toOutput()
    }

    @Transactional(readOnly = true)
    fun listByPerson(input: ListEmailsInput): Page<EmailOutput> =
        emailRepository
            .findAllByPersonIdAndStatus(input.personId, EmailEntity.STATUS_ACTIVE, input.pageable)
            .map { it.toOutput() }

    @Transactional
    override fun anonymizeByPersonId(input: AnonymizeContactsInput): Int {
        val emails =
            emailRepository
                .findAllByPersonId(input.personId)
                .filter { it.status != EmailEntity.STATUS_ANONYMIZED }
        emails.forEach { it.anonymize(input.identity) }
        emailRepository.saveAll(emails)
        logger.info("Emails anonymized: personId={}, count={}", input.personId, emails.size)
        return emails.size
    }

    private fun EmailEntity.toOutput(): EmailOutput =
        EmailOutput(
            id = id,
            personId = personId,
            emailAddress = emailAddress,
            verified = verified,
            status = status,
            createdAt = createdAt,
        )
}
