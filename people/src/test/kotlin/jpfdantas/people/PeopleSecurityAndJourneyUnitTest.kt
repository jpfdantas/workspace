package jpfdantas.people

import dev.openfeature.sdk.Client
import dev.openfeature.sdk.FlagEvaluationDetails
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import jakarta.servlet.FilterChain
import jpfdantas.people.anonymization.PersonAnonymizedEvent
import jpfdantas.people.anonymization.internal.AnonymizationReconciliationWorker
import jpfdantas.people.anonymization.internal.AnonymizationRequestEntity
import jpfdantas.people.anonymization.internal.AnonymizationRequestRepository
import jpfdantas.people.client.ContactPointsClient
import jpfdantas.people.common.BusinessRuleViolationException
import jpfdantas.people.common.PiiMasker
import jpfdantas.people.config.DistributedRateLimiter
import jpfdantas.people.config.ServiceAccountAuthContext
import jpfdantas.people.config.TechnicalConfig
import jpfdantas.people.config.TokenExchangeAccessTokenService
import jpfdantas.people.config.TokenExchangeInput
import jpfdantas.people.consent.ConsentService
import jpfdantas.people.consent.GrantConsentInput
import jpfdantas.people.consent.internal.ConsentRepository
import jpfdantas.people.journey.JourneyEvaluationInput
import jpfdantas.people.journey.JourneyService
import jpfdantas.people.journey.internal.FullJourneyExecutionStrategy
import jpfdantas.people.journey.internal.SimplifiedJourneyExecutionStrategy
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.context.ApplicationEventPublisher
import org.springframework.dao.QueryTimeoutException
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.ValueOperations
import org.springframework.data.redis.core.script.RedisScript
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.authentication.TestingAuthenticationToken
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProvider
import org.springframework.security.oauth2.client.registration.ClientRegistration
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository
import org.springframework.security.oauth2.core.AuthorizationGrantType
import org.springframework.security.oauth2.core.OAuth2AccessToken
import tools.jackson.databind.json.JsonMapper
import java.time.Instant
import java.util.UUID

class PeopleSecurityAndJourneyUnitTest {
    private val objectMapper = JsonMapper.builder().build()

    @Test
    fun `should isolate token exchange cache strictly by subject token and renew before expiry`() {
        val registration = buildTokenExchangeRegistration()
        val repo = mockk<ClientRegistrationRepository>()
        every { repo.findByRegistrationId("contact-points-token-exchange") } returns registration

        val provider = mockk<OAuth2AuthorizedClientProvider>()
        val redis = mockk<StringRedisTemplate>()
        val valueOps = mockk<ValueOperations<String, String>>(relaxed = true)
        every { redis.opsForValue() } returns valueOps
        every { valueOps.get(any()) } returns null

        every { provider.authorize(any()) } returnsMany
            listOf(
                authorizedClientFor(registration, "user-a", "exchanged-for-user-a", 120L),
                authorizedClientFor(registration, "user-b", "exchanged-for-user-b", 120L),
                authorizedClientFor(registration, "user-expiring", "exchanged-near-expiry", 20L),
                authorizedClientFor(registration, "user-expiring", "exchanged-renewed", 120L),
            )

        val service = TokenExchangeAccessTokenService(repo, provider, redis, objectMapper, SimpleMeterRegistry())

        val inputUserA =
            TokenExchangeInput(
                registrationId = "contact-points-token-exchange",
                subjectToken = "raw-jwt-user-a",
                subject = "user-a",
                scopes = setOf("contacts:write"),
            )
        val inputUserB =
            TokenExchangeInput(
                registrationId = "contact-points-token-exchange",
                subjectToken = "raw-jwt-user-b",
                subject = "user-b",
                scopes = setOf("contacts:write"),
            )
        val inputExpiring =
            TokenExchangeInput(
                registrationId = "contact-points-token-exchange",
                subjectToken = "raw-jwt-user-expiring",
                subject = "user-expiring",
                scopes = setOf("contacts:write"),
            )

        val tokenA1 = service.resolveToken(inputUserA, TestingAuthenticationToken("user-a", null))
        val tokenA2 = service.resolveToken(inputUserA, TestingAuthenticationToken("user-a", null))
        val tokenB = service.resolveToken(inputUserB, TestingAuthenticationToken("user-b", null))
        val tokenExpiringFirst = service.resolveToken(inputExpiring, TestingAuthenticationToken("user-expiring", null))
        val tokenExpiringSecond = service.resolveToken(inputExpiring, TestingAuthenticationToken("user-expiring", null))

        assertEquals("exchanged-for-user-a", tokenA1)
        assertEquals("exchanged-for-user-a", tokenA2)
        assertEquals("exchanged-for-user-b", tokenB)
        assertEquals("exchanged-near-expiry", tokenExpiringFirst)
        assertEquals("exchanged-renewed", tokenExpiringSecond)
        assertNotEquals(service.buildCacheKey(inputUserA), service.buildCacheKey(inputUserB))
        verify(exactly = 4) { provider.authorize(any()) }
    }

    private fun buildTokenExchangeRegistration(): ClientRegistration =
        ClientRegistration
            .withRegistrationId("contact-points-token-exchange")
            .clientId("people-service")
            .clientSecret("secret")
            .authorizationGrantType(AuthorizationGrantType.TOKEN_EXCHANGE)
            .tokenUri("http://localhost:8090/token")
            .scope("contacts:write")
            .build()

    private fun authorizedClientFor(
        registration: ClientRegistration,
        principal: String,
        tokenValue: String,
        expiresInSeconds: Long,
    ): OAuth2AuthorizedClient =
        OAuth2AuthorizedClient(
            registration,
            principal,
            OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER,
                tokenValue,
                Instant.now(),
                Instant.now().plusSeconds(expiresInSeconds),
            ),
        )

    @Test
    fun `should fail-open when Redis times out and return 429 with Retry-After when rate limit exceeded`() {
        val redis = mockk<StringRedisTemplate>()
        val meterRegistry = SimpleMeterRegistry()
        val limiter = DistributedRateLimiter(redis, TechnicalConfig(), objectMapper, meterRegistry)
        val chain = mockk<FilterChain>(relaxed = true)

        every {
            redis.execute<List<*>>(
                any<RedisScript<List<*>>>(),
                any<List<String>>(),
                any<String>(),
                any<String>(),
                any<String>(),
                any<String>(),
            )
        } throws
            QueryTimeoutException("Redis partition")

        val reqOpen = MockHttpServletRequest("GET", "/v1/people")
        val resOpen = MockHttpServletResponse()
        limiter.doFilter(reqOpen, resOpen, chain)
        assertEquals(200, resOpen.status)
        assertEquals(1.0, meterRegistry.counter("rate_limit_redis_failures_total").count())
        verify(exactly = 1) { chain.doFilter(reqOpen, resOpen) }

        every {
            redis.execute<List<*>>(
                any<RedisScript<List<*>>>(),
                any<List<String>>(),
                any<String>(),
                any<String>(),
                any<String>(),
                any<String>(),
            )
        } returns
            listOf(0L, 0L, 5L)
        val reqLimited = MockHttpServletRequest("GET", "/v1/people")
        val resLimited = MockHttpServletResponse()
        limiter.doFilter(reqLimited, resLimited, chain)
        assertEquals(429, resLimited.status)
        assertEquals("5", resLimited.getHeader("Retry-After"))
        assertTrue(resLimited.contentAsString.contains("TOO_MANY_REQUESTS"))
    }

    @Test
    fun `should select journey strategy dynamically from OpenFeature variant`() {
        val openFeatureClient = mockk<Client>()
        every {
            openFeatureClient.getStringDetails(JourneyService.FLAG_KEY, any(), any())
        } returns
            FlagEvaluationDetails
                .builder<String>()
                .flagKey(JourneyService.FLAG_KEY)
                .variant("variant-B")
                .value("""{"mode":"SIMPLIFIED","enrichContactPoints":false,"asyncAudit":true}""")
                .build()

        val journeyService =
            JourneyService(
                openFeatureClient = openFeatureClient,
                strategies = listOf(FullJourneyExecutionStrategy(), SimplifiedJourneyExecutionStrategy()),
                objectMapper = objectMapper,
            )

        val decision =
            journeyService.evaluateJourney(
                JourneyEvaluationInput(clientId = "client-b", journeyType = "ONBOARDING", channel = "MOBILE"),
            )
        assertEquals("variant-B", decision.plan.variantName)
        assertEquals("SIMPLIFIED", decision.plan.mode)
        assertEquals(false, decision.plan.enrichContactPoints)
        assertEquals(listOf("VALIDATE_IDENTITY", "RECORD_LGPD_CONSENT", "PUBLISH_OUTBOX_AUDIT"), decision.steps)
    }

    @Test
    fun `should enforce LGPD Art 14 guardian verification for minors and mask CPF`() {
        assertEquals("***.***.***-01", PiiMasker.maskCpf("12345678901"))
        val consentService = ConsentService(mockk<ConsentRepository>(), mockk<ApplicationEventPublisher>())
        assertThrows(BusinessRuleViolationException::class.java) {
            consentService.grantConsent(
                GrantConsentInput(
                    personId = UUID.randomUUID(),
                    purpose = "MARKETING",
                    isMinor = true,
                    guardianVerified = false,
                    actorId = "actor-1",
                ),
            )
        }
    }

    @Test
    fun `should reconcile PENDING_PROPAGATION anonymizations once downstream recovers and keep pending on failure`() {
        val personId = UUID.randomUUID()
        val req1 =
            AnonymizationRequestEntity(
                id = UUID.randomUUID(),
                personId = personId,
                subjectHash = "hash-1",
                status = AnonymizationRequestEntity.STATUS_PENDING_PROPAGATION,
                contactPointsPropagated = false,
                requestedAt = Instant.now().minusSeconds(60),
                requestedBy = "titular-demo",
            )
        val req2 =
            AnonymizationRequestEntity(
                id = UUID.randomUUID(),
                personId = personId,
                subjectHash = "hash-1",
                status = AnonymizationRequestEntity.STATUS_PENDING_PROPAGATION,
                contactPointsPropagated = false,
                requestedAt = Instant.now().minusSeconds(30),
                requestedBy = "titular-demo",
            )

        val repo = mockk<AnonymizationRequestRepository>()
        every {
            repo.findAllByStatusOrderByRequestedAtAsc(
                AnonymizationRequestEntity.STATUS_PENDING_PROPAGATION,
                any(),
            )
        } returns listOf(req1, req2)
        every { repo.save(any()) } answers { firstArg() }

        val client = mockk<ContactPointsClient>()
        every { client.propagateAnonymizationAsServiceAccount(personId) } returnsMany listOf(false, true)

        val publisher = mockk<ApplicationEventPublisher>(relaxed = true)
        val meterRegistry = SimpleMeterRegistry()
        val worker =
            AnonymizationReconciliationWorker(
                anonymizationRepository = repo,
                contactPointsClient = client,
                eventPublisher = publisher,
                meterRegistry = meterRegistry,
            )

        assertEquals(0, worker.reconcilePendingPropagations())
        assertEquals(AnonymizationRequestEntity.STATUS_PENDING_PROPAGATION, req1.status)
        assertEquals(2.0, meterRegistry.counter("anonymization_reconciliation_failed_total").count())

        assertEquals(2, worker.reconcilePendingPropagations())
        assertEquals(AnonymizationRequestEntity.STATUS_COMPLETED, req1.status)
        assertEquals(AnonymizationRequestEntity.STATUS_COMPLETED, req2.status)
        assertTrue(req1.contactPointsPropagated && req2.contactPointsPropagated)
        assertTrue(req1.completedAt != null && req2.completedAt != null)
        assertEquals(2.0, meterRegistry.counter("anonymization_reconciliation_succeeded_total").count())
        verify(exactly = 2) { client.propagateAnonymizationAsServiceAccount(personId) }
        verify(exactly = 2) { publisher.publishEvent(any<PersonAnonymizedEvent>()) }
    }

    @Test
    fun `should resolve service account token inside ServiceAccountAuthContext`() {
        val registration =
            ClientRegistration
                .withRegistrationId("contact-points-service-account")
                .clientId("people-service")
                .clientSecret("secret")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .tokenUri("http://localhost:8090/token")
                .scope("contacts:write")
                .build()
        val repo = mockk<ClientRegistrationRepository>()
        every { repo.findByRegistrationId("contact-points-service-account") } returns registration

        val provider = mockk<OAuth2AuthorizedClientProvider>()
        every { provider.authorize(any()) } returns
            authorizedClientFor(registration, "people-service", "service-account-jwt", 120L)

        val redis = mockk<StringRedisTemplate>()
        val valueOps = mockk<ValueOperations<String, String>>(relaxed = true)
        every { redis.opsForValue() } returns valueOps
        every { valueOps.get(any()) } returns null

        val service = TokenExchangeAccessTokenService(repo, provider, redis, objectMapper, SimpleMeterRegistry())
        val token =
            ServiceAccountAuthContext.runAsServiceAccount {
                assertTrue(ServiceAccountAuthContext.isActive())
                service.resolveServiceAccountToken("contact-points-service-account")
            }

        assertEquals("service-account-jwt", token)
        assertTrue(!ServiceAccountAuthContext.isActive())
    }
}
