package jpfdantas.people.config

import io.github.resilience4j.circuitbreaker.CircuitBreaker
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.cloud.context.scope.refresh.RefreshScopeRefreshedEvent
import org.springframework.context.ApplicationListener
import org.springframework.stereotype.Component

/**
 * Rebuilds HTTP timeouts, RateLimiter settings, and Resilience4j CircuitBreaker configs
 * cleanly upon [RefreshScopeRefreshedEvent].
 */
@Component
class TechnicalConfigRefreshListener(
    private val technicalConfigProvider: ObjectProvider<TechnicalConfig>,
    private val requestFactory: ReloadableClientHttpRequestFactory,
    private val circuitBreakerRegistry: CircuitBreakerRegistry,
    private val distributedRateLimiter: DistributedRateLimiter,
) : ApplicationListener<RefreshScopeRefreshedEvent> {
    private val logger = LoggerFactory.getLogger(TechnicalConfigRefreshListener::class.java)

    override fun onApplicationEvent(event: RefreshScopeRefreshedEvent) {
        val current = technicalConfigProvider.getObject()
        requestFactory.reload(current.http)
        distributedRateLimiter.reload(current.rateLimit)
        val updatedConfig = TechnicalResilienceConfiguration.buildCircuitBreakerConfig(current.circuitBreaker)
        val names =
            circuitBreakerRegistry.allCircuitBreakers.map { it.name }.toSet() +
                TechnicalResilienceConfiguration.CONTACT_POINTS_CIRCUIT_BREAKER
        names.forEach { name ->
            circuitBreakerRegistry.replace(name, CircuitBreaker.of(name, updatedConfig))
        }
        logger.info(
            "Reloaded technical config: connectTimeoutMs={}, readTimeoutMs={}, failureRate={}, replenishRate={}",
            current.http.connectTimeoutMs,
            current.http.readTimeoutMs,
            current.circuitBreaker.failureRateThreshold,
            current.rateLimit.replenishRate,
        )
    }
}
