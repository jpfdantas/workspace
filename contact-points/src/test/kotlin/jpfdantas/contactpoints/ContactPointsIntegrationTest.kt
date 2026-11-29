package jpfdantas.contactpoints

import jpfdantas.contactpoints.address.internal.AddressEntity
import jpfdantas.contactpoints.address.internal.AddressRepository
import jpfdantas.contactpoints.email.internal.EmailEntity
import jpfdantas.contactpoints.email.internal.EmailRepository
import jpfdantas.contactpoints.phone.internal.PhoneEntity
import jpfdantas.contactpoints.phone.internal.PhoneRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName
import java.util.UUID

@Testcontainers
@SpringBootTest(
    properties = [
        "management.server.port=",
        "management.opentelemetry.tracing.export.enabled=false",
    ],
)
@AutoConfigureMockMvc
class ContactPointsIntegrationTest {
    @TestConfiguration
    class TestSecurityConfig {
        @Bean
        @Primary
        fun testJwtDecoder(): JwtDecoder =
            JwtDecoder { token ->
                Jwt
                    .withTokenValue(token)
                    .header("alg", "none")
                    .subject("titular-123")
                    .claim("scope", "contacts:write")
                    .build()
            }
    }

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var addressRepository: AddressRepository

    @Autowired
    private lateinit var phoneRepository: PhoneRepository

    @Autowired
    private lateinit var emailRepository: EmailRepository

    @Test
    fun `should enforce scopes and protect actuator admin endpoints`() {
        mockMvc
            .get("/v1/contact-points/addresses/cep/01310100")
            .andExpect {
                status { isUnauthorized() }
                jsonPath("$.apiVersion") { value("1.0") }
                jsonPath("$.error.code") { value(401) }
            }

        mockMvc
            .get("/v1/contact-points/addresses/cep/01310100") {
                with(jwt().authorities(SimpleGrantedAuthority("SCOPE_people:write")))
            }.andExpect {
                status { isForbidden() }
                jsonPath("$.error.code") { value(403) }
            }

        mockMvc
            .get("/actuator/loggers") {
                with(jwt().authorities(SimpleGrantedAuthority("SCOPE_contacts:write")))
            }.andExpect {
                status { isForbidden() }
            }
    }

    @Test
    fun `should create contacts and propagate LGPD anonymization with RFC 8693 actor claim`() {
        val personId = UUID.randomUUID()
        val contactsJwt =
            jwt()
                .jwt { builder ->
                    builder.subject("user-123")
                    builder.claim("act", mapOf("sub" to "people-service"))
                }.authorities(SimpleGrantedAuthority("SCOPE_contacts:write"))

        createContactsForPerson(personId, contactsJwt)

        mockMvc
            .delete("/v1/contact-points/people/$personId") {
                with(contactsJwt)
            }.andExpect {
                status { isOk() }
                jsonPath("$.data.anonymizedCount") { value(3) }
            }

        val addresses = addressRepository.findAllByPersonId(personId)
        val phones = phoneRepository.findAllByPersonId(personId)
        val emails = emailRepository.findAllByPersonId(personId)
        assertEquals(AddressEntity.STATUS_ANONYMIZED, addresses.single().status)
        assertEquals("people-service", addresses.single().actorId)
        assertEquals(PhoneEntity.STATUS_ANONYMIZED, phones.single().status)
        assertEquals(EmailEntity.STATUS_ANONYMIZED, emails.single().status)
    }

    private fun createContactsForPerson(
        personId: UUID,
        contactsJwt: JwtRequestPostProcessor,
    ) {
        mockMvc
            .post("/v1/contact-points/addresses") {
                with(contactsJwt)
                contentType = MediaType.APPLICATION_JSON
                content =
                    """
                    {
                      "personId": "$personId",
                      "postalCode": "01310-100",
                      "street": "Avenida Paulista",
                      "number": "1000",
                      "neighborhood": "Bela Vista",
                      "city": "Sao Paulo",
                      "state": "SP"
                    }
                    """.trimIndent()
            }.andExpect {
                status { isCreated() }
                jsonPath("$.apiVersion") { value("1.0") }
                jsonPath("$.data.postalCode") { value("01310100") }
            }

        mockMvc
            .post("/v1/contact-points/phones") {
                with(contactsJwt)
                contentType = MediaType.APPLICATION_JSON
                content =
                    """
                    {
                      "personId": "$personId",
                      "e164Number": "+5511999998888",
                      "channel": "SMS"
                    }
                    """.trimIndent()
            }.andExpect {
                status { isCreated() }
                jsonPath("$.data.e164Number") { value("+5511999998888") }
            }

        mockMvc
            .post("/v1/contact-points/emails") {
                with(contactsJwt)
                contentType = MediaType.APPLICATION_JSON
                content =
                    """
                    {
                      "personId": "$personId",
                      "emailAddress": "Titular@Example.COM"
                    }
                    """.trimIndent()
            }.andExpect {
                status { isCreated() }
                jsonPath("$.data.emailAddress") { value("titular@example.com") }
            }
    }

    companion object {
        @Container
        @ServiceConnection
        val postgres: PostgreSQLContainer =
            PostgreSQLContainer(
                DockerImageName
                    .parse("mirror.gcr.io/library/postgres:16-alpine")
                    .asCompatibleSubstituteFor("postgres"),
            )
    }
}
