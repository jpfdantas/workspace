package jpfdantas.people.consent.internal

import jakarta.validation.Valid
import jpfdantas.people.common.ActorContextResolver
import jpfdantas.people.common.GoogleDataResponse
import jpfdantas.people.common.GooglePageResponse
import jpfdantas.people.consent.ConsentOutput
import jpfdantas.people.consent.ConsentService
import jpfdantas.people.consent.GrantConsentInput
import jpfdantas.people.consent.ListConsentsInput
import jpfdantas.people.consent.RevokeConsentInput
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/v1/people/{personId}/consents")
class ConsentController(
    private val consentService: ConsentService,
    private val actorContextResolver: ActorContextResolver,
) {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun grantConsent(
        @PathVariable personId: UUID,
        @Valid @RequestBody request: GrantConsentRequest,
    ): GoogleDataResponse<ConsentResponse> {
        val actor = actorContextResolver.currentIdentity().subject
        val output =
            consentService.grantConsent(
                GrantConsentInput(
                    personId = personId,
                    purpose = request.purpose,
                    legalBasis = request.legalBasis,
                    isMinor = request.isMinor,
                    guardianVerified = request.guardianVerified,
                    actorId = actor,
                ),
            )
        return GoogleDataResponse(data = output.toResponse())
    }

    @GetMapping
    fun listConsents(
        @PathVariable personId: UUID,
        @PageableDefault(size = DEFAULT_PAGE_SIZE) pageable: Pageable,
    ): GooglePageResponse<ConsentResponse> =
        GooglePageResponse.from(
            consentService.listByPerson(ListConsentsInput(personId = personId, pageable = pageable)).map {
                it.toResponse()
            },
        )

    @DeleteMapping("/{consentId}")
    fun revokeConsent(
        @PathVariable personId: UUID,
        @PathVariable consentId: UUID,
    ): GoogleDataResponse<ConsentResponse> =
        GoogleDataResponse(
            data =
                consentService
                    .revokeConsent(
                        RevokeConsentInput(
                            personId = personId,
                            consentId = consentId,
                            actorId = actorContextResolver.currentIdentity().subject,
                        ),
                    ).toResponse(),
        )

    private fun ConsentOutput.toResponse(): ConsentResponse =
        ConsentResponse(
            id = id,
            personId = personId,
            purpose = purpose,
            legalBasis = legalBasis,
            granted = granted,
            guardianVerified = guardianVerified,
            grantedAt = grantedAt,
            revokedAt = revokedAt,
        )

    companion object {
        private const val DEFAULT_PAGE_SIZE = 20
    }
}
