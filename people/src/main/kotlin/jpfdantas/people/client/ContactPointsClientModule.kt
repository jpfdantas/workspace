package jpfdantas.people.client

import io.github.resilience4j.circuitbreaker.CallNotPermittedException
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry
import jpfdantas.people.common.GoogleDataResponse
import jpfdantas.people.config.ReloadableClientHttpRequestFactory
import jpfdantas.people.config.ServiceAccountAuthContext
import jpfdantas.people.config.TechnicalResilienceConfiguration
import jpfdantas.people.config.TokenExchangeAccessTokenService
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Component
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.support.RestClientAdapter
import org.springframework.web.service.annotation.DeleteExchange
import org.springframework.web.service.annotation.HttpExchange
import org.springframework.web.service.annotation.PostExchange
import org.springframework.web.service.invoker.HttpServiceProxyFactory
import java.util.UUID

data class ContactEmailPayload(
    val personId: UUID,
    val emailAddress: String,
)

data class ContactPhonePayload(
    val personId: UUID,
    val e164Number: String,
    val channel: String = "SMS",
)

data class ContactPointCreatedPayload(
    val id: UUID,
    val personId: UUID,
    val status: String,
)

data class ContactAnonymizationPayload(
    val personId: UUID,
    val anonymizedCount: Int,
)

data class SyncContactsInput(
    val personId: UUID,
    val email: String? = null,
    val phoneE164: String? = null,
)

data class ContactSyncResult(
    val synced: Boolean,
    val fallbackTriggered: Boolean,
)

/**
 * Declarative Spring HTTP Interface consuming `contact-points` over `RestClient` (ADR-007, ADR-015).
 */
@HttpExchange("/v1/contact-points")
interface ContactPointsHttpClient {
    @PostExchange("/emails")
    fun createEmail(
        @RequestBody request: ContactEmailPayload,
    ): GoogleDataResponse<ContactPointCreatedPayload>

    @PostExchange("/phones")
    fun createPhone(
        @RequestBody request: ContactPhonePayload,
    ): GoogleDataResponse<ContactPointCreatedPayload>

    @DeleteExchange("/people/{personId}")
    fun anonymizePersonContacts(
        @PathVariable personId: UUID,
    ): GoogleDataResponse<ContactAnonymizationPayload>
}

@Configuration
class ContactPointsClientConfiguration {
    @Bean
    fun contactPointsHttpClient(
        @Value("\${integration.contact-points.base-url:http://localhost:8081}") baseUrl: String,
        requestFactory: ReloadableClientHttpRequestFactory,
        tokenExchangeService: TokenExchangeAccessTokenService,
    ): ContactPointsHttpClient {
        val restClient =
            RestClient
                .builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .requestInterceptor { request, body, execution ->
                    val token =
                        if (ServiceAccountAuthContext.isActive()) {
                            tokenExchangeService.resolveServiceAccountToken(SERVICE_ACCOUNT_REGISTRATION)
                        } else {
                            tokenExchangeService.exchangeFromCurrentSecurityContext(TOKEN_EXCHANGE_REGISTRATION)
                        }
                    request.headers.set(HttpHeaders.AUTHORIZATION, "Bearer $token")
                    execution.execute(request, body)
                }.build()
        val adapter = RestClientAdapter.create(restClient)
        return HttpServiceProxyFactory.builderFor(adapter).build().createClient(ContactPointsHttpClient::class.java)
    }

    companion object {
        const val TOKEN_EXCHANGE_REGISTRATION = "contact-points-token-exchange"
        const val SERVICE_ACCOUNT_REGISTRATION = "contact-points-service-account"
    }
}

/**
 * Resilient client orchestrating `contact-points` calls with Resilience4j CircuitBreaker and safe fallbacks.
 */
@Component
class ContactPointsClient(
    private val httpClient: ContactPointsHttpClient,
    private val circuitBreakerRegistry: CircuitBreakerRegistry,
) {
    private val logger = LoggerFactory.getLogger(ContactPointsClient::class.java)

    fun syncInitialContacts(input: SyncContactsInput): ContactSyncResult {
        if (input.email == null && input.phoneE164 == null) {
            return ContactSyncResult(synced = true, fallbackTriggered = false)
        }
        val circuitBreaker =
            circuitBreakerRegistry.circuitBreaker(TechnicalResilienceConfiguration.CONTACT_POINTS_CIRCUIT_BREAKER)
        return try {
            circuitBreaker.executeSupplier {
                input.email?.let {
                    httpClient.createEmail(ContactEmailPayload(personId = input.personId, emailAddress = it))
                }
                input.phoneE164?.let {
                    httpClient.createPhone(ContactPhonePayload(personId = input.personId, e164Number = it))
                }
                ContactSyncResult(synced = true, fallbackTriggered = false)
            }
        } catch (ex: CallNotPermittedException) {
            logger.warn("Circuit breaker OPEN during contact sync: personId={}, reason={}", input.personId, ex.message)
            ContactSyncResult(synced = false, fallbackTriggered = true)
        } catch (ex: RestClientException) {
            logger.warn(
                "Downstream contact-points unavailable during sync: personId={}, error={}",
                input.personId,
                ex::class.simpleName,
            )
            ContactSyncResult(synced = false, fallbackTriggered = true)
        }
    }

    fun propagateAnonymization(personId: UUID): Boolean =
        executeAnonymizationPropagation(personId = personId, useServiceAccount = false)

    fun propagateAnonymizationAsServiceAccount(personId: UUID): Boolean =
        executeAnonymizationPropagation(personId = personId, useServiceAccount = true)

    private fun executeAnonymizationPropagation(
        personId: UUID,
        useServiceAccount: Boolean,
    ): Boolean {
        val circuitBreaker =
            circuitBreakerRegistry.circuitBreaker(TechnicalResilienceConfiguration.CONTACT_POINTS_CIRCUIT_BREAKER)
        return try {
            circuitBreaker.executeSupplier {
                if (useServiceAccount) {
                    ServiceAccountAuthContext.runAsServiceAccount {
                        httpClient.anonymizePersonContacts(personId)
                    }
                } else {
                    httpClient.anonymizePersonContacts(personId)
                }
                true
            }
        } catch (ex: CallNotPermittedException) {
            logger.warn(
                "Circuit breaker OPEN during anonymization propagation: personId={}, reason={}",
                personId,
                ex.message,
            )
            false
        } catch (ex: RestClientException) {
            logger.warn(
                "Failed to propagate anonymization to contact-points, queued for reconciliation: personId={}, err={}",
                personId,
                ex::class.simpleName,
            )
            false
        }
    }
}
