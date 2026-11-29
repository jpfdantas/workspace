package jpfdantas.people.config

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry
import org.springframework.beans.factory.ObjectProvider
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Duration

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
