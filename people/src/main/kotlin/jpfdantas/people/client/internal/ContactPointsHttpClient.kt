package jpfdantas.people.client.internal

import jpfdantas.people.common.GoogleDataResponse
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.service.annotation.DeleteExchange
import org.springframework.web.service.annotation.HttpExchange
import org.springframework.web.service.annotation.PostExchange
import java.util.UUID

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
