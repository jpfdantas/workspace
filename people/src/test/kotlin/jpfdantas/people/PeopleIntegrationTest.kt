package jpfdantas.people

import eu.rekawek.toxiproxy.ToxiproxyClient
import eu.rekawek.toxiproxy.model.ToxicDirection
import io.github.resilience4j.circuitbreaker.CircuitBreaker
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry
import jpfdantas.people.anonymization.AnonymizationReconciliationService
import jpfdantas.people.anonymization.AnonymizationRequestEntity
import jpfdantas.people.anonymization.AnonymizationRequestRepository
import jpfdantas.people.audit.AuditTrailRepository
import jpfdantas.people.audit.JourneyTelemetryEventRepository
import jpfdantas.people.config.DistributedRateLimiter
import jpfdantas.people.config.TechnicalConfig
import jpfdantas.people.config.TechnicalResilienceConfiguration
import jpfdantas.people.config.TokenExchangeAccessTokenService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.cloud.context.scope.refresh.RefreshScope
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.core.env.ConfigurableEnvironment
import org.springframework.core.env.MapPropertySource
import org.springframework.http.MediaType
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProvider
import org.springframework.security.oauth2.core.OAuth2AccessToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.Network
import org.testcontainers.images.builder.Transferable
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.toxiproxy.ToxiproxyContainer
import org.testcontainers.utility.DockerImageName
import java.time.Instant
import java.util.UUID

@Testcontainers
@SpringBootTest(
    properties = [
        "management.server.port=",
        "management.opentelemetry.tracing.export.enabled=false",
        "integration.unleash.enabled=false",
        "integration.anonymization.reconciliation.enabled=false",
        "technical.http.connect-timeout-ms=300",
        "technical.http.read-timeout-ms=500",
        "technical.circuit-breaker.sliding-window-size=2",
        "technical.circuit-breaker.failure-rate-threshold=50",
        "technical.circuit-breaker.wait-duration-in-open-state-ms=500",
    ],
)
@AutoConfigureMockMvc
class PeopleIntegrationTest {
    @TestConfiguration
    class IntegrationTestOverrides {
        @Bean
        @Primary
        fun stubTokenExchangeAuthorizedClientProvider(): OAuth2AuthorizedClientProvider =
            OAuth2AuthorizedClientProvider { context ->
                OAuth2AuthorizedClient(
                    context.clientRegistration,
                    context.principal.name,
                    OAuth2AccessToken(
                        OAuth2AccessToken.TokenType.BEARER,
                        "mock-exchanged-contacts-token",
                        Instant.now(),
                        Instant.now().plusSeconds(300),
                    ),
                )
            }
    }

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var auditTrailRepository: AuditTrailRepository

    @Autowired
    private lateinit var telemetryRepository: JourneyTelemetryEventRepository

    @Autowired
    private lateinit var anonymizationRepository: AnonymizationRequestRepository

    @Autowired
    private lateinit var anonymizationReconciliationService: AnonymizationReconciliationService

    @Autowired
    private lateinit var circuitBreakerRegistry: CircuitBreakerRegistry

    @Autowired
    private lateinit var environment: ConfigurableEnvironment

    @Autowired
    private lateinit var refreshScope: RefreshScope

    @Autowired
    private lateinit var technicalConfigProvider: ObjectProvider<TechnicalConfig>

    @Autowired
    private lateinit var distributedRateLimiter: DistributedRateLimiter

    @Autowired
    private lateinit var tokenExchangeService: TokenExchangeAccessTokenService

    @Test
    fun `should register person, write PII-free outbox audit & telemetry, and survive Toxiproxy chaos`() {
        val peopleJwt =
            jwt()
                .jwt { it.subject("titular-demo") }
                .authorities(SimpleGrantedAuthority("SCOPE_people:write"))

        val personId = registerDemoPerson(peopleJwt)

        val audits = auditTrailRepository.findAll().filter { it.personId == personId }
        assertTrue(audits.isNotEmpty())
        assertTrue(audits.none { it.metadata.toString().contains("12345678901") })

        val telemetry = telemetryRepository.findAll().filter { it.personId == personId }
        assertEquals(1, telemetry.size)
        assertEquals("client-alpha", telemetry.single().clientId)

        verifyCircuitBreakerOpensAndRecovers(personId, peopleJwt)
    }

    private fun registerDemoPerson(peopleJwt: JwtRequestPostProcessor): UUID {
        val responseJson =
            mockMvc
                .post("/v1/people") {
                    with(peopleJwt)
                    contentType = MediaType.APPLICATION_JSON
                    content =
                        """
                        {
                          "fullName": "Maria Silva",
                          "cpf": "12345678901",
                          "birthDate": "1992-05-10",
                          "initialEmail": "maria@example.com",
                          "initialPhoneE164": "+5511999990000",
                          "clientId": "client-alpha",
                          "journeyType": "ONBOARDING",
                          "channel": "WEB"
                        }
                        """.trimIndent()
                }.andExpect {
                    status { isCreated() }
                    jsonPath("$.apiVersion") { value("1.0") }
                    jsonPath("$.data.status") { value("ACTIVE") }
                    jsonPath("$.data.contactsSynced") { value(true) }
                }.andReturn()
                .response
                .contentAsString
        val personIdMatch = Regex(""""id":"([0-9a-f-]+)"""").find(responseJson)
        return UUID.fromString(requireNotNull(personIdMatch).groupValues[1])
    }

    private fun verifyCircuitBreakerOpensAndRecovers(
        personId: UUID,
        peopleJwt: JwtRequestPostProcessor,
    ) {
        val latencyToxic =
            contactPointsProxy.toxics().latency("downstream-delay", ToxicDirection.DOWNSTREAM, 1500)
        try {
            repeat(2) {
                mockMvc
                    .post("/v1/people/$personId/anonymize") {
                        with(peopleJwt)
                    }.andExpect {
                        status { isAccepted() }
                        jsonPath("$.data.status") { value("PENDING_PROPAGATION") }
                        jsonPath("$.data.contactPointsPropagated") { value(false) }
                    }
            }
            val cb =
                circuitBreakerRegistry.circuitBreaker(
                    TechnicalResilienceConfiguration.CONTACT_POINTS_CIRCUIT_BREAKER,
                )
            assertEquals(CircuitBreaker.State.OPEN, cb.state)
        } finally {
            latencyToxic.remove()
        }

        Thread.sleep(700)
        mockMvc
            .post("/v1/people/$personId/anonymize") {
                with(peopleJwt)
            }.andExpect {
                status { isAccepted() }
                jsonPath("$.data.status") { value("COMPLETED") }
                jsonPath("$.data.contactPointsPropagated") { value(true) }
            }
        val cbAfter =
            circuitBreakerRegistry.circuitBreaker(
                TechnicalResilienceConfiguration.CONTACT_POINTS_CIRCUIT_BREAKER,
            )
        assertEquals(CircuitBreaker.State.CLOSED, cbAfter.state)
        assertFalse(anonymizationRepository.findAll().none { it.personId == personId && it.contactPointsPropagated })

        val reconciled = anonymizationReconciliationService.reconcilePendingPropagations()
        assertEquals(2, reconciled)
        assertTrue(
            anonymizationRepository
                .findAll()
                .filter { it.personId == personId }
                .all { it.status == AnonymizationRequestEntity.STATUS_COMPLETED && it.contactPointsPropagated },
        )
    }

    @Test
    fun `should dynamically refresh TechnicalConfig, CircuitBreakerRegistry, and RateLimiter on RefreshScope`() {
        environment.propertySources.addFirst(
            MapPropertySource(
                "dynamic-refresh-test",
                mapOf(
                    "technical.http.read-timeout-ms" to "4500",
                    "technical.circuit-breaker.sliding-window-size" to "25",
                    "technical.rate-limit.replenish-rate" to "99",
                ),
            ),
        )
        refreshScope.refreshAll()

        assertEquals(4500L, technicalConfigProvider.getObject().http.readTimeoutMs)
        assertEquals(99, technicalConfigProvider.getObject().rateLimit.replenishRate)
        val cb = circuitBreakerRegistry.circuitBreaker(TechnicalResilienceConfiguration.CONTACT_POINTS_CIRCUIT_BREAKER)
        assertEquals(25, cb.circuitBreakerConfig.slidingWindowSize)
        assertTrue(::distributedRateLimiter.isInitialized)
        assertTrue(::tokenExchangeService.isInitialized)
    }

    companion object {
        private val network: Network = Network.newNetwork()

        @Container
        @ServiceConnection
        val postgres: PostgreSQLContainer =
            PostgreSQLContainer(
                DockerImageName
                    .parse("mirror.gcr.io/library/postgres:16-alpine")
                    .asCompatibleSubstituteFor("postgres"),
            )

        @Container
        val redis: GenericContainer<*> =
            GenericContainer(DockerImageName.parse("mirror.gcr.io/library/redis:7-alpine"))
                .withExposedPorts(6379)

        @Container
        val downstreamNginx: GenericContainer<*> =
            GenericContainer(DockerImageName.parse("mirror.gcr.io/library/nginx:alpine"))
                .withNetwork(network)
                .withNetworkAliases("contact-points-mock")
                .withCopyToContainer(
                    Transferable.of(
                        """
                        server {
                            listen 8081;
                            location / {
                                default_type application/json;
                                return 200 '{"apiVersion":"1.0","data":{"id":"00000000-0000-0000-0000-000000000000","personId":"00000000-0000-0000-0000-000000000000","status":"ACTIVE","anonymizedCount":1}}';
                            }
                        }
                        """.trimIndent(),
                    ),
                    "/etc/nginx/conf.d/default.conf",
                ).withExposedPorts(8081)

        @Container
        val toxiproxy: ToxiproxyContainer =
            ToxiproxyContainer(DockerImageName.parse("ghcr.io/shopify/toxiproxy:2.9.0"))
                .withNetwork(network)
                .withExposedPorts(8474, 8666)

        private lateinit var contactPointsProxy: eu.rekawek.toxiproxy.Proxy

        @JvmStatic
        @BeforeAll
        fun setupProxy() {
            val client = ToxiproxyClient(toxiproxy.host, toxiproxy.controlPort)
            contactPointsProxy = client.createProxy("contact-points", "0.0.0.0:8666", "contact-points-mock:8081")
        }

        @JvmStatic
        @DynamicPropertySource
        fun registerProperties(registry: DynamicPropertyRegistry) {
            registry.add("spring.data.redis.host") { redis.host }
            registry.add("spring.data.redis.port") { redis.getMappedPort(6379) }
            registry.add("integration.contact-points.base-url") {
                "http://${toxiproxy.host}:${toxiproxy.getMappedPort(8666)}"
            }
        }
    }
}
