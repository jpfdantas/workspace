package jpfdantas.people.config

import io.github.resilience4j.circuitbreaker.CircuitBreaker
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.cloud.context.config.annotation.RefreshScope
import org.springframework.cloud.context.scope.refresh.RefreshScopeRefreshedEvent
import org.springframework.context.ApplicationListener
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.ScopedProxyMode
import org.springframework.http.HttpMethod
import org.springframework.http.client.ClientHttpRequest
import org.springframework.http.client.ClientHttpRequestFactory
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.stereotype.Component
import java.net.URI
import java.net.http.HttpClient
import java.time.Duration
import java.util.concurrent.atomic.AtomicReference

/**
 * Dynamically reloadable technical parameters bound from ConfigMaps / mounted YAML (ADR-020).
 * Uses [ScopedProxyMode.NO] so Spring AOT does not embed a non-serializable RefreshScope proxy factory.
 */
@Component
@RefreshScope(proxyMode = ScopedProxyMode.NO)
@ConfigurationProperties(prefix = "technical")
class TechnicalConfig {
    var http: HttpProperties = HttpProperties()
    var circuitBreaker: CircuitBreakerProperties = CircuitBreakerProperties()
    var rateLimit: RateLimitProperties = RateLimitProperties()

    class HttpProperties {
        var connectTimeoutMs: Long = DEFAULT_CONNECT_TIMEOUT_MS
        var readTimeoutMs: Long = DEFAULT_READ_TIMEOUT_MS
    }

    class CircuitBreakerProperties {
        var failureRateThreshold: Float = DEFAULT_FAILURE_RATE_THRESHOLD
        var waitDurationInOpenStateMs: Long = DEFAULT_WAIT_DURATION_MS
        var slidingWindowSize: Int = DEFAULT_SLIDING_WINDOW_SIZE
    }

    class RateLimitProperties {
        var replenishRate: Int = DEFAULT_REPLENISH_RATE
        var burstCapacity: Int = DEFAULT_BURST_CAPACITY
    }

    companion object {
        private const val DEFAULT_CONNECT_TIMEOUT_MS = 1000L
        private const val DEFAULT_READ_TIMEOUT_MS = 2000L
        private const val DEFAULT_FAILURE_RATE_THRESHOLD = 50.0f
        private const val DEFAULT_WAIT_DURATION_MS = 10000L
        private const val DEFAULT_SLIDING_WINDOW_SIZE = 10
        private const val DEFAULT_REPLENISH_RATE = 20
        private const val DEFAULT_BURST_CAPACITY = 40
    }
}

/**
 * Delegating [ClientHttpRequestFactory] allowing atomic timeout reloads without connection pool leaks.
 */
class ReloadableClientHttpRequestFactory(
    initialHttp: TechnicalConfig.HttpProperties,
) : ClientHttpRequestFactory {
    private val delegate = AtomicReference(buildFactory(initialHttp))

    override fun createRequest(
        uri: URI,
        httpMethod: HttpMethod,
    ): ClientHttpRequest = delegate.get().createRequest(uri, httpMethod)

    fun reload(http: TechnicalConfig.HttpProperties) {
        delegate.set(buildFactory(http))
    }

    private fun buildFactory(http: TechnicalConfig.HttpProperties): JdkClientHttpRequestFactory {
        val client =
            HttpClient
                .newBuilder()
                .connectTimeout(Duration.ofMillis(http.connectTimeoutMs))
                .build()
        return JdkClientHttpRequestFactory(client).apply {
            setReadTimeout(Duration.ofMillis(http.readTimeoutMs))
        }
    }
}

@Configuration
class TechnicalResilienceConfiguration {
    @Bean
    fun reloadableClientHttpRequestFactory(
        technicalConfigProvider: ObjectProvider<TechnicalConfig>,
    ): ReloadableClientHttpRequestFactory = ReloadableClientHttpRequestFactory(technicalConfigProvider.getObject().http)

    @Bean
    fun circuitBreakerRegistry(technicalConfigProvider: ObjectProvider<TechnicalConfig>): CircuitBreakerRegistry =
        CircuitBreakerRegistry.of(buildCircuitBreakerConfig(technicalConfigProvider.getObject().circuitBreaker))

    companion object {
        const val CONTACT_POINTS_CIRCUIT_BREAKER = "contact-points"

        fun buildCircuitBreakerConfig(props: TechnicalConfig.CircuitBreakerProperties): CircuitBreakerConfig =
            CircuitBreakerConfig
                .custom()
                .failureRateThreshold(props.failureRateThreshold)
                .waitDurationInOpenState(Duration.ofMillis(props.waitDurationInOpenStateMs))
                .slidingWindowSize(props.slidingWindowSize)
                .minimumNumberOfCalls(props.slidingWindowSize)
                .build()
    }
}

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
