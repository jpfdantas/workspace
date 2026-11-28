package jpfdantas.contactpoints.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.cloud.context.config.annotation.RefreshScope
import org.springframework.context.annotation.ScopedProxyMode
import org.springframework.stereotype.Component

/**
 * Dynamically reloadable technical parameters bound from ConfigMaps / mounted YAML (ADR-020).
 * Uses [ScopedProxyMode.NO] so GraalVM / Spring AOT can process the bean definition cleanly.
 */
@Component
@RefreshScope(proxyMode = ScopedProxyMode.NO)
@ConfigurationProperties(prefix = "technical")
class TechnicalConfig {
    var http: HttpProperties = HttpProperties()
    var validation: ValidationProperties = ValidationProperties()

    class HttpProperties {
        var connectTimeoutMs: Long = DEFAULT_CONNECT_TIMEOUT_MS
        var readTimeoutMs: Long = DEFAULT_READ_TIMEOUT_MS
    }

    class ValidationProperties {
        var strictCepLookup: Boolean = true
    }

    companion object {
        private const val DEFAULT_CONNECT_TIMEOUT_MS = 1000L
        private const val DEFAULT_READ_TIMEOUT_MS = 2000L
    }
}
