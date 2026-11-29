package jpfdantas.contactpoints.phone

import jpfdantas.contactpoints.common.AnonymizeContactsInput
import jpfdantas.contactpoints.common.PersonContactAnonymizer
import jpfdantas.contactpoints.common.PiiMasker
import jpfdantas.contactpoints.phone.internal.PhoneEntity
import jpfdantas.contactpoints.phone.internal.PhoneRepository
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Page
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class PhoneService(
    private val phoneRepository: PhoneRepository,
) : PersonContactAnonymizer {
    private val logger = LoggerFactory.getLogger(PhoneService::class.java)

    @Transactional
    fun createPhone(input: CreatePhoneInput): PhoneOutput {
        val entity =
            PhoneEntity(
                id = UUID.randomUUID(),
                personId = input.personId,
                e164Number = input.e164Number.trim(),
                channel = input.channel.uppercase(),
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
        return saved.toOutput()
    }

    @Transactional(readOnly = true)
    fun listByPerson(input: ListPhonesInput): Page<PhoneOutput> =
        phoneRepository
            .findAllByPersonIdAndStatus(input.personId, PhoneEntity.STATUS_ACTIVE, input.pageable)
            .map { it.toOutput() }

    @Transactional
    override fun anonymizeByPersonId(input: AnonymizeContactsInput): Int {
        val phones =
            phoneRepository
                .findAllByPersonId(input.personId)
                .filter { it.status != PhoneEntity.STATUS_ANONYMIZED }
        phones.forEach { it.anonymize(input.identity) }
        phoneRepository.saveAll(phones)
        logger.info("Phones anonymized: personId={}, count={}", input.personId, phones.size)
        return phones.size
    }

    private fun PhoneEntity.toOutput(): PhoneOutput =
        PhoneOutput(
            id = id,
            personId = personId,
            e164Number = e164Number,
            channel = channel,
            verified = verified,
            status = status,
            createdAt = createdAt,
        )
}
