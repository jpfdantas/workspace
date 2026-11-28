package jpfdantas.contactpoints

import io.mockk.every
import io.mockk.mockk
import jpfdantas.contactpoints.address.AddressRepository
import jpfdantas.contactpoints.address.AddressService
import jpfdantas.contactpoints.address.CreateAddressInput
import jpfdantas.contactpoints.address.CreateAddressRequest
import jpfdantas.contactpoints.common.ActorIdentity
import jpfdantas.contactpoints.common.AnonymizeContactsCommand
import jpfdantas.contactpoints.common.BusinessRuleViolationException
import jpfdantas.contactpoints.common.PiiMasker
import jpfdantas.contactpoints.config.TechnicalConfig
import jpfdantas.contactpoints.email.EmailEntity
import jpfdantas.contactpoints.email.EmailRepository
import jpfdantas.contactpoints.email.EmailService
import jpfdantas.contactpoints.phone.PhoneEntity
import jpfdantas.contactpoints.phone.PhoneRepository
import jpfdantas.contactpoints.phone.PhoneService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.ObjectProvider
import java.util.UUID

class ContactPointsUnitTest {
    @Test
    fun `should mask PII fields without exposing raw values`() {
        assertEquals("t***@example.com", PiiMasker.maskEmail("titular@example.com"))
        assertEquals("****9999", PiiMasker.maskPhone("+5511999999999"))
        assertEquals("01***-***", PiiMasker.maskPostalCode("01310100"))
    }

    @Test
    fun `should normalize CEP and reject invalid UF when strict lookup is enabled`() {
        val repository = mockk<AddressRepository>()
        val configProvider = mockk<ObjectProvider<TechnicalConfig>>()
        every { configProvider.getObject() } returns TechnicalConfig()
        every { repository.save(any()) } answers { firstArg() }

        val service = AddressService(repository, configProvider)
        val identity = ActorIdentity(subject = "user-1", actor = "people-service")

        val created =
            service.createAddress(
                CreateAddressInput(
                    request =
                        CreateAddressRequest(
                            personId = UUID.randomUUID(),
                            postalCode = "01310-100",
                            street = "Avenida Paulista",
                            number = "1000",
                            neighborhood = "Bela Vista",
                            city = "Sao Paulo",
                            state = "sp",
                        ),
                    identity = identity,
                ),
            )
        assertEquals("01310100", created.postalCode)
        assertEquals("SP", created.state)

        assertThrows(BusinessRuleViolationException::class.java) {
            service.createAddress(
                CreateAddressInput(
                    request =
                        CreateAddressRequest(
                            personId = UUID.randomUUID(),
                            postalCode = "01310100",
                            street = "Rua A",
                            number = "10",
                            neighborhood = "Centro",
                            city = "Cidade",
                            state = "XX",
                        ),
                    identity = identity,
                ),
            )
        }
    }

    @Test
    fun `should anonymize phone and email entities cleanly`() {
        val personId = UUID.randomUUID()
        val identity = ActorIdentity(subject = "user-1", actor = "people-service")

        val phoneRepo = mockk<PhoneRepository>()
        val phoneEntity =
            PhoneEntity(
                id = UUID.randomUUID(),
                personId = personId,
                e164Number = "+5511999998888",
                channel = "SMS",
                createdBy = "user-1",
            )
        every { phoneRepo.findAllByPersonId(personId) } returns listOf(phoneEntity)
        every { phoneRepo.saveAll(any<List<PhoneEntity>>()) } answers { firstArg() }
        val phoneCount = PhoneService(phoneRepo).anonymizeByPersonId(AnonymizeContactsCommand(personId, identity))
        assertEquals(1, phoneCount)
        assertEquals(PhoneEntity.STATUS_ANONYMIZED, phoneEntity.status)
        assertEquals("+0000000000", phoneEntity.e164Number)
        assertEquals("people-service", phoneEntity.actorId)

        val emailRepo = mockk<EmailRepository>()
        val emailEntity =
            EmailEntity(
                id = UUID.randomUUID(),
                personId = personId,
                emailAddress = "real@example.com",
                createdBy = "user-1",
            )
        every { emailRepo.findAllByPersonId(personId) } returns listOf(emailEntity)
        every { emailRepo.saveAll(any<List<EmailEntity>>()) } answers { firstArg() }
        val emailCount = EmailService(emailRepo).anonymizeByPersonId(AnonymizeContactsCommand(personId, identity))
        assertEquals(1, emailCount)
        assertEquals(EmailEntity.STATUS_ANONYMIZED, emailEntity.status)
        assertEquals("people-service", emailEntity.actorId)
    }

    @Test
    fun `should lookup known and regional CEPs deterministically`() {
        val repository = mockk<AddressRepository>()
        val configProvider = mockk<ObjectProvider<TechnicalConfig>>()
        every { configProvider.getObject() } returns TechnicalConfig()
        val service = AddressService(repository, configProvider)

        val paulista = service.lookupCep("01310-100")
        assertEquals("SP", paulista.state)
        assertEquals("Sao Paulo", paulista.city)
    }
}
