package jpfdantas.contactpoints.common.internal

import jpfdantas.contactpoints.common.ActorContextResolver
import jpfdantas.contactpoints.common.AnonymizeContactsInput
import jpfdantas.contactpoints.common.GoogleDataResponse
import jpfdantas.contactpoints.common.PersonContactAnonymizer
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

/**
 * Coordinates LGPD Art. 18 elimination/anonymization across all contact-point modules for a person.
 */
@RestController
@RequestMapping("/v1/contact-points/people")
class ContactPointAnonymizationController(
    private val anonymizers: List<PersonContactAnonymizer>,
    private val actorContextResolver: ActorContextResolver,
) {
    @DeleteMapping("/{personId}")
    fun anonymizeAllForPerson(
        @PathVariable personId: UUID,
    ): GoogleDataResponse<ContactPointsAnonymizationResponse> {
        val identity = actorContextResolver.currentIdentity()
        val input = AnonymizeContactsInput(personId = personId, identity = identity)
        val total = anonymizers.sumOf { it.anonymizeByPersonId(input) }
        return GoogleDataResponse(
            data =
                ContactPointsAnonymizationResponse(
                    personId = personId,
                    anonymizedCount = total,
                    anonymizedAt = Instant.now(),
                ),
        )
    }
}
