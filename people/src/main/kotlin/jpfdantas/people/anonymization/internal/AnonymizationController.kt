package jpfdantas.people.anonymization.internal

import jpfdantas.people.anonymization.AnonymizationService
import jpfdantas.people.anonymization.AnonymizePersonInput
import jpfdantas.people.common.ActorContextResolver
import jpfdantas.people.common.GoogleDataResponse
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/v1/people/{personId}/anonymize")
class AnonymizationController(
    private val anonymizationService: AnonymizationService,
    private val actorContextResolver: ActorContextResolver,
) {
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun anonymizePerson(
        @PathVariable personId: UUID,
    ): GoogleDataResponse<AnonymizationResponse> {
        val output =
            anonymizationService.anonymizePerson(
                AnonymizePersonInput(
                    personId = personId,
                    actorId = actorContextResolver.currentIdentity().subject,
                ),
            )
        return GoogleDataResponse(
            data =
                AnonymizationResponse(
                    requestId = output.requestId,
                    personId = output.personId,
                    status = output.status,
                    contactPointsPropagated = output.contactPointsPropagated,
                    revokedConsents = output.revokedConsents,
                    requestedAt = output.requestedAt,
                    completedAt = output.completedAt,
                ),
        )
    }
}
