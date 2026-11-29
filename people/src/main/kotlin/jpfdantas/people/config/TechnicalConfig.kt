package jpfdantas.people.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.cloud.context.config.annotation.RefreshScope
import org.springframework.context.annotation.ScopedProxyMode
import org.springframework.stereotype.Component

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
