package jpfdantas.people.config

import io.micrometer.core.instrument.MeterRegistry
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import jpfdantas.people.common.ErrorBody
import jpfdantas.people.common.GoogleErrorResponse
import org.slf4j.LoggerFactory
import org.springframework.core.io.ClassPathResource
import org.springframework.dao.DataAccessException
import org.springframework.data.redis.RedisSystemException
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.DefaultRedisScript
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.authentication.AnonymousAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import tools.jackson.databind.ObjectMapper
import java.time.Instant
import java.util.concurrent.atomic.AtomicReference

/**
 * Post-authentication distributed Token Bucket rate limiter backed by Redis Lua script.
 * Implements fail-open degradation when Redis is unavailable (ADR-014).
 */
@Component
class DistributedRateLimiter(
    private val redisTemplate: StringRedisTemplate,
    technicalConfig: TechnicalConfig,
    private val objectMapper: ObjectMapper,
    private val meterRegistry: MeterRegistry,
) : OncePerRequestFilter() {
    private val log = LoggerFactory.getLogger(DistributedRateLimiter::class.java)
    private val rateLimitRef = AtomicReference(technicalConfig.rateLimit)
    private val tokenBucketScript: DefaultRedisScript<List<*>> =
        DefaultRedisScript<List<*>>().apply {
            setLocation(ClassPathResource("scripts/token_bucket.lua"))
            resultType = List::class.java
        }

    fun reload(updated: TechnicalConfig.RateLimitProperties) {
        rateLimitRef.set(updated)
    }

    override fun shouldNotFilter(request: HttpServletRequest): Boolean = request.requestURI.startsWith("/actuator")

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val keyPrefix = resolveKeyPrefix(request)
        val decision = evaluateBucket(keyPrefix)
        if (!decision.allowed) {
            meterRegistry.counter("rate_limit_rejected_total").increment()
            writeTooManyRequests(response, decision.retryAfterSeconds)
            return
        }
        response.setHeader("X-RateLimit-Remaining", decision.remaining.toString())
        filterChain.doFilter(request, response)
    }

    private fun evaluateBucket(keyPrefix: String): RateLimitDecision {
        val rateConfig = rateLimitRef.get()
        val nowSeconds = Instant.now().epochSecond.toString()
        return try {
            val result =
                redisTemplate.execute(
                    tokenBucketScript,
                    listOf("$keyPrefix:tokens", "$keyPrefix:timestamp"),
                    rateConfig.replenishRate.toString(),
                    rateConfig.burstCapacity.toString(),
                    nowSeconds,
                    "1",
                )
            parseDecision(result, rateConfig.burstCapacity.toLong())
        } catch (ex: DataAccessException) {
            failOpen(ex)
        } catch (ex: RedisSystemException) {
            failOpen(ex)
        }
    }

    private fun parseDecision(
        result: List<*>?,
        defaultRemaining: Long,
    ): RateLimitDecision {
        if (result == null || result.size < RESULT_SIZE) {
            return RateLimitDecision(allowed = true, remaining = defaultRemaining, retryAfterSeconds = 0L)
        }
        val allowed = (result[0] as? Number)?.toLong() == 1L
        val remaining = (result[1] as? Number)?.toLong() ?: defaultRemaining
        val retryAfter = (result[2] as? Number)?.toLong() ?: 1L
        return RateLimitDecision(allowed = allowed, remaining = remaining, retryAfterSeconds = retryAfter)
    }

    private fun failOpen(ex: RuntimeException): RateLimitDecision {
        log.warn("Redis unavailable for rate limiting, failing open: reason={}", ex::class.simpleName)
        meterRegistry.counter("rate_limit_redis_failures_total").increment()
        return RateLimitDecision(
            allowed = true,
            remaining = rateLimitRef.get().burstCapacity.toLong(),
            retryAfterSeconds = 0L,
        )
    }

    private fun resolveKeyPrefix(request: HttpServletRequest): String {
        val authentication = SecurityContextHolder.getContext().authentication
        return when {
            authentication is JwtAuthenticationToken -> {
                val principalId =
                    authentication.token.subject
                        ?: authentication.token.getClaimAsString("azp")
                        ?: authentication.name
                "rate_limit:sub:$principalId"
            }
            authentication != null &&
                authentication.isAuthenticated &&
                authentication !is AnonymousAuthenticationToken -> {
                "rate_limit:client:${authentication.name}"
            }
            else -> {
                "rate_limit:ip:${request.remoteAddr ?: "unknown"}"
            }
        }
    }

    private fun writeTooManyRequests(
        response: HttpServletResponse,
        retryAfterSeconds: Long,
    ) {
        val status = HttpStatus.TOO_MANY_REQUESTS
        response.status = status.value()
        response.setHeader("Retry-After", retryAfterSeconds.toString())
        response.contentType = MediaType.APPLICATION_JSON_VALUE
        val body =
            GoogleErrorResponse(
                error =
                    ErrorBody(
                        code = status.value(),
                        message = "Rate limit exceeded. Retry after $retryAfterSeconds seconds.",
                        status = status.name,
                    ),
            )
        response.writer.write(objectMapper.writeValueAsString(body))
    }

    private data class RateLimitDecision(
        val allowed: Boolean,
        val remaining: Long,
        val retryAfterSeconds: Long,
    )

    companion object {
        private const val RESULT_SIZE = 3
    }
}
