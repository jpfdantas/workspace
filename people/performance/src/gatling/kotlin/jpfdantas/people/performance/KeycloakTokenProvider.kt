package jpfdantas.people.performance

import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicReference

/**
 * Fetches and caches OAuth2 access tokens from Keycloak outside the measured Gatling hot path,
 * preventing IdP saturation from distorting isolated `people` load metrics.
 */
object KeycloakTokenProvider {
    private const val HTTP_OK = 200
    private const val CONNECT_TIMEOUT_SECONDS = 5L
    private const val REQUEST_TIMEOUT_SECONDS = 10L
    private const val CACHE_TTL_SECONDS = 180L

    private val accessTokenRegex = Regex(""""access_token"\s*:\s*"([^"]+)"""")
    private val httpClient =
        HttpClient
            .newBuilder()
            .connectTimeout(Duration.ofSeconds(CONNECT_TIMEOUT_SECONDS))
            .build()
    private val cachedToken = AtomicReference<CachedToken?>()

    fun fetchAccessToken(tokenUrl: String): String {
        val now = Instant.now()
        val current = cachedToken.get()
        if (current != null && current.expiresAt.isAfter(now)) {
            return current.value
        }
        val fresh = requestNewToken(tokenUrl)
        cachedToken.set(CachedToken(value = fresh, expiresAt = now.plusSeconds(CACHE_TTL_SECONDS)))
        return fresh
    }

    private fun requestNewToken(tokenUrl: String): String {
        val formBody = buildFormBody()
        val request =
            HttpRequest
                .newBuilder()
                .uri(URI.create(tokenUrl))
                .timeout(Duration.ofSeconds(REQUEST_TIMEOUT_SECONDS))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formBody))
                .build()
        val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())
        check(response.statusCode() == HTTP_OK) {
            "Keycloak token request failed with status ${response.statusCode()}"
        }
        val match = accessTokenRegex.find(response.body())
        return checkNotNull(match?.groupValues?.get(1)) {
            "Keycloak token response did not contain access_token"
        }
    }

    private fun buildFormBody(): String {
        val params =
            listOf(
                "grant_type" to "password",
                "client_id" to System.getProperty("keycloak.clientId", "external-client"),
                "client_secret" to System.getProperty("keycloak.clientSecret", "local-external-client-secret"),
                "username" to System.getProperty("keycloak.username", "titular-demo"),
                "password" to System.getProperty("keycloak.password", "local-demo-password"),
                "scope" to "openid people:write",
            )
        return params.joinToString("&") { (key, value) ->
            "${encode(key)}=${encode(value)}"
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8)

    private data class CachedToken(
        val value: String,
        val expiresAt: Instant,
    )
}
