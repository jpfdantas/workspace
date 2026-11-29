package jpfdantas.people.config

import org.springframework.http.HttpMethod
import org.springframework.http.client.ClientHttpRequest
import org.springframework.http.client.ClientHttpRequestFactory
import org.springframework.http.client.JdkClientHttpRequestFactory
import java.net.URI
import java.net.http.HttpClient
import java.time.Duration
import java.util.concurrent.atomic.AtomicReference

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
