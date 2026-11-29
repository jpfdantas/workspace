package jpfdantas.people.config

import io.micrometer.core.instrument.MeterRegistry
import jpfdantas.people.common.DownstreamServiceException
import jpfdantas.people.common.PiiMasker
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.dao.DataAccessException
import org.springframework.data.redis.RedisSystemException
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.security.authentication.AbstractAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.security.core.authority.AuthorityUtils
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.client.ClientCredentialsOAuth2AuthorizedClientProvider
import org.springframework.security.oauth2.client.DelegatingOAuth2AuthorizedClientProvider
import org.springframework.security.oauth2.client.OAuth2AuthorizationContext
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProvider
import org.springframework.security.oauth2.client.TokenExchangeOAuth2AuthorizedClientProvider
import org.springframework.security.oauth2.client.endpoint.RestClientClientCredentialsTokenResponseClient
import org.springframework.security.oauth2.client.endpoint.RestClientTokenExchangeTokenResponseClient
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository
import org.springframework.security.oauth2.core.OAuth2AccessToken
import org.springframework.security.oauth2.core.OAuth2AuthorizationException
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient
import tools.jackson.core.JacksonException
import tools.jackson.databind.ObjectMapper
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Collections

data class TokenExchangeInput(
    val registrationId: String,
    val subjectToken: String,
    val subject: String,
    val scopes: Set<String>,
)

data class CachedExchangedToken(
    val accessToken: String,
    val expiresAtEpochSecond: Long,
    val scopes: Set<String>,
)

@Configuration
class RedisTokenExchangeClientConfiguration {
    @Bean
    fun tokenExchangeAuthorizedClientProvider(
        requestFactory: ReloadableClientHttpRequestFactory,
    ): OAuth2AuthorizedClientProvider {
        val restClient = RestClient.builder().requestFactory(requestFactory).build()
        val tokenExchangeResponseClient =
            RestClientTokenExchangeTokenResponseClient().apply {
                setRestClient(restClient)
            }
        val tokenExchangeProvider =
            TokenExchangeOAuth2AuthorizedClientProvider().apply {
                setAccessTokenResponseClient(tokenExchangeResponseClient)
            }
        val clientCredentialsResponseClient =
            RestClientClientCredentialsTokenResponseClient().apply {
                setRestClient(restClient)
            }
        val clientCredentialsProvider =
            ClientCredentialsOAuth2AuthorizedClientProvider().apply {
                setAccessTokenResponseClient(clientCredentialsResponseClient)
            }
        return DelegatingOAuth2AuthorizedClientProvider(tokenExchangeProvider, clientCredentialsProvider)
    }
}

/**
 * Thread-scoped marker enabling service-account (`client_credentials`) authentication exclusively
 * inside background reconciliation workers that have no active user JWT.
 */
object ServiceAccountAuthContext {
    private val active = ThreadLocal.withInitial { false }

    fun isActive(): Boolean = active.get()

    fun <T> runAsServiceAccount(block: () -> T): T {
        val previous = active.get()
        active.set(true)
        return try {
            block()
        } finally {
            if (previous) {
                active.set(true)
            } else {
                active.remove()
            }
        }
    }
}

/**
 * Performs OAuth2 Token Exchange (RFC 8693) with strict per-subject L1/L2 Redis caching (ADR-016).
 */
@Service
class TokenExchangeAccessTokenService(
    private val clientRegistrationRepository: ClientRegistrationRepository,
    private val authorizedClientProvider: OAuth2AuthorizedClientProvider,
    private val redisTemplate: StringRedisTemplate,
    private val objectMapper: ObjectMapper,
    private val meterRegistry: MeterRegistry,
) {
    private val logger = LoggerFactory.getLogger(TokenExchangeAccessTokenService::class.java)
    private val clock: Clock = Clock.systemUTC()

    private val l1Cache: MutableMap<String, CachedExchangedToken> =
        Collections.synchronizedMap(
            object : LinkedHashMap<String, CachedExchangedToken>(L1_CAPACITY, LOAD_FACTOR, true) {
                override fun removeEldestEntry(
                    eldest: MutableMap.MutableEntry<String, CachedExchangedToken>?,
                ): Boolean = size > L1_CAPACITY
            },
        )

    fun exchangeFromCurrentSecurityContext(registrationId: String): String {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication !is JwtAuthenticationToken) {
            throw DownstreamServiceException(
                reason = "missing_subject_token",
                message = "Active JWT authentication required for RFC 8693 token exchange",
            )
        }
        val registration =
            clientRegistrationRepository.findByRegistrationId(registrationId)
                ?: throw DownstreamServiceException(
                    reason = "unknown_client_registration",
                    message = "OAuth2 client registration '$registrationId' not configured",
                )
        val input =
            TokenExchangeInput(
                registrationId = registrationId,
                subjectToken = authentication.token.tokenValue,
                subject = authentication.token.subject ?: authentication.name,
                scopes = registration.scopes,
            )
        return resolveToken(input = input, principal = authentication)
    }

    fun resolveServiceAccountToken(registrationId: String): String {
        val registration =
            clientRegistrationRepository.findByRegistrationId(registrationId)
                ?: throw DownstreamServiceException(
                    reason = "unknown_client_registration",
                    message = "OAuth2 client registration '$registrationId' not configured",
                )
        val input =
            TokenExchangeInput(
                registrationId = registrationId,
                subjectToken = "client_credentials:${registration.clientId}",
                subject = "service-account:${registration.clientId}",
                scopes = registration.scopes,
            )
        return resolveToken(input = input, principal = ServiceAccountPrincipal(registration.clientId))
    }

    fun resolveToken(
        input: TokenExchangeInput,
        principal: Authentication,
    ): String {
        val cacheKey = buildCacheKey(input)
        val cachedL1 = l1Cache[cacheKey]?.takeIf { isStillValid(it) }
        if (cachedL1 != null) {
            meterRegistry.counter("token_exchange_cache_hits", "level", "l1").increment()
            return cachedL1.accessToken
        }

        val cachedL2 = readFromRedis(cacheKey)?.takeIf { isStillValid(it) }
        if (cachedL2 != null) {
            l1Cache[cacheKey] = cachedL2
            meterRegistry.counter("token_exchange_cache_hits", "level", "l2").increment()
            return cachedL2.accessToken
        }

        meterRegistry.counter("token_exchange_cache_misses").increment()
        val exchanged = performTokenExchange(input, principal)
        storeInCaches(cacheKey, exchanged)
        return exchanged.accessToken
    }

    fun buildCacheKey(input: TokenExchangeInput): String {
        val scopeKey = input.scopes.sorted().joinToString(",")
        val tokenDigest = PiiMasker.sha256Hex(input.subjectToken)
        return "token-exchange:${input.registrationId}:${input.subject}:$scopeKey:$tokenDigest"
    }

    private fun performTokenExchange(
        input: TokenExchangeInput,
        principal: Authentication,
    ): CachedExchangedToken {
        val registration =
            requireNotNull(clientRegistrationRepository.findByRegistrationId(input.registrationId)) {
                "OAuth2 client registration '${input.registrationId}' not configured"
            }
        val subjectPrincipal = SubjectTokenPrincipal(principal, input.subjectToken)
        val context =
            OAuth2AuthorizationContext
                .withClientRegistration(registration)
                .principal(subjectPrincipal)
                .build()
        val authorizedClient =
            try {
                authorizedClientProvider.authorize(context)
            } catch (ex: OAuth2AuthorizationException) {
                throw DownstreamServiceException(
                    reason = "token_exchange_failed",
                    message = "Failed to exchange OAuth2 token: ${ex.error.errorCode}",
                    cause = ex,
                )
            }
                ?: throw DownstreamServiceException(
                    reason = "token_exchange_empty",
                    message = "Token exchange provider returned no authorized client",
                )

        val token = authorizedClient.accessToken
        val expiresAt = token.expiresAt ?: clock.instant().plusSeconds(DEFAULT_EXPIRES_SECONDS)
        return CachedExchangedToken(
            accessToken = token.tokenValue,
            expiresAtEpochSecond = expiresAt.epochSecond,
            scopes = token.scopes,
        )
    }

    private fun readFromRedis(cacheKey: String): CachedExchangedToken? =
        try {
            val json = redisTemplate.opsForValue().get(cacheKey)
            json?.let { objectMapper.readValue(it, CachedExchangedToken::class.java) }
        } catch (ex: DataAccessException) {
            logger.warn("Redis unavailable reading token exchange cache: {}", ex::class.simpleName)
            null
        } catch (ex: RedisSystemException) {
            logger.warn("Redis system error reading token exchange cache: {}", ex::class.simpleName)
            null
        } catch (ex: JacksonException) {
            logger.warn("Corrupted token exchange cache entry ignored: {}", ex::class.simpleName)
            null
        }

    private fun storeInCaches(
        cacheKey: String,
        token: CachedExchangedToken,
    ) {
        val ttlSeconds = maxOf(0L, token.expiresAtEpochSecond - clock.instant().epochSecond - SAFETY_MARGIN_SECONDS)
        if (ttlSeconds <= 0L) {
            return
        }
        l1Cache[cacheKey] = token
        try {
            val serialized = objectMapper.writeValueAsString(token)
            redisTemplate.opsForValue().set(cacheKey, serialized, Duration.ofSeconds(ttlSeconds))
        } catch (ex: DataAccessException) {
            logger.warn("Redis unavailable writing token exchange cache: {}", ex::class.simpleName)
        } catch (ex: RedisSystemException) {
            logger.warn("Redis system error writing token exchange cache: {}", ex::class.simpleName)
        }
    }

    private fun isStillValid(token: CachedExchangedToken): Boolean =
        token.expiresAtEpochSecond > clock.instant().epochSecond + SAFETY_MARGIN_SECONDS

    private class SubjectTokenPrincipal(
        private val delegate: Authentication,
        private val rawToken: String,
    ) : AbstractAuthenticationToken(delegate.authorities) {
        init {
            isAuthenticated = delegate.isAuthenticated
        }

        override fun getCredentials(): Any =
            OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER,
                rawToken,
                Instant.now().minusSeconds(1),
                Instant.now().plusSeconds(DEFAULT_EXPIRES_SECONDS),
            )

        override fun getPrincipal(): Any = delegate.principal ?: delegate.name

        override fun getName(): String = delegate.name
    }

    private class ServiceAccountPrincipal(
        private val clientId: String,
    ) : AbstractAuthenticationToken(AuthorityUtils.NO_AUTHORITIES) {
        init {
            isAuthenticated = true
        }

        override fun getCredentials(): Any = ""

        override fun getPrincipal(): Any = clientId

        override fun getName(): String = clientId
    }

    companion object {
        private const val L1_CAPACITY = 1000
        private const val LOAD_FACTOR = 0.75f
        private const val SAFETY_MARGIN_SECONDS = 30L
        private const val DEFAULT_EXPIRES_SECONDS = 300L
    }
}
