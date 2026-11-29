package jpfdantas.people.client

import io.github.resilience4j.circuitbreaker.CallNotPermittedException
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry
import jpfdantas.people.client.internal.ContactEmailPayload
import jpfdantas.people.client.internal.ContactPhonePayload
import jpfdantas.people.client.internal.ContactPointsHttpClient
import jpfdantas.people.config.ServiceAccountAuthContext
import jpfdantas.people.config.TechnicalResilienceConfiguration
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClientException
import java.util.UUID

/**
 * Resilient client orchestrating `contact-points` calls with Resilience4j CircuitBreaker and safe fallbacks.
 */
@Service
class ContactPointsClient(
    private val httpClient: ContactPointsHttpClient,
    private val circuitBreakerRegistry: CircuitBreakerRegistry,
) {
    private val logger = LoggerFactory.getLogger(ContactPointsClient::class.java)

    fun syncInitialContacts(input: SyncContactsInput): SyncContactsOutput {
        if (input.email == null && input.phoneE164 == null) {
            return SyncContactsOutput(synced = true, fallbackTriggered = false)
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
                SyncContactsOutput(synced = true, fallbackTriggered = false)
            }
        } catch (ex: CallNotPermittedException) {
            logger.warn("Circuit breaker OPEN during contact sync: personId={}, reason={}", input.personId, ex.message)
            SyncContactsOutput(synced = false, fallbackTriggered = true)
        } catch (ex: RestClientException) {
            logger.warn(
                "Downstream contact-points unavailable during sync: personId={}, error={}",
                input.personId,
                ex::class.simpleName,
            )
            SyncContactsOutput(synced = false, fallbackTriggered = true)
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
