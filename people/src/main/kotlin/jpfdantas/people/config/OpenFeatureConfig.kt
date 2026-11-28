package jpfdantas.people.config

import dev.openfeature.contrib.providers.unleash.UnleashProvider
import dev.openfeature.contrib.providers.unleash.UnleashProviderConfig
import dev.openfeature.sdk.Client
import dev.openfeature.sdk.NoOpProvider
import dev.openfeature.sdk.OpenFeatureAPI
import io.getunleash.util.UnleashConfig
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Configures CNCF OpenFeature SDK backed by Unleash (AGPLv3) with resilient in-memory fallback (ADR-019).
 */
@Configuration
class OpenFeatureConfig {
    private val logger = LoggerFactory.getLogger(OpenFeatureConfig::class.java)

    @Bean
    @ConditionalOnMissingBean
    fun openFeatureClient(
        @Value("\${integration.unleash.enabled:true}") enabled: Boolean,
        @Value("\${integration.unleash.api-url:http://localhost:4242/api}") apiUrl: String,
        @Value("\${integration.unleash.api-token:default:development.local-client-token}") apiToken: String,
        @Value("\${integration.unleash.app-name:people}") appName: String,
    ): Client {
        val api = OpenFeatureAPI.getInstance()
        if (!enabled) {
            api.setProvider(NoOpProvider())
            return api.client
        }

        val unleashConfigBuilder =
            UnleashConfig
                .builder()
                .appName(appName)
                .unleashAPI(apiUrl)
                .apiKey(apiToken)
                .synchronousFetchOnInitialisation(false)
                .startupExceptionHandler { ex ->
                    logger.warn("Unleash unavailable at startup, using in-memory defaults: {}", ex::class.simpleName)
                }

        val providerConfig =
            UnleashProviderConfig
                .builder()
                .unleashConfigBuilder(unleashConfigBuilder)
                .build()

        api.setProvider(UnleashProvider(providerConfig))
        return api.client
    }
}
