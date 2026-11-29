package jpfdantas.people.registration.internal

import jakarta.validation.Valid
import jpfdantas.people.common.ActorContextResolver
import jpfdantas.people.common.GoogleDataResponse
import jpfdantas.people.common.GooglePageResponse
import jpfdantas.people.registration.PersonOutput
import jpfdantas.people.registration.PersonRegistrationService
import jpfdantas.people.registration.RegisterPersonInput
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/v1/people")
class PersonController(
    private val registrationService: PersonRegistrationService,
    private val actorContextResolver: ActorContextResolver,
) {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun registerPerson(
        @Valid @RequestBody request: CreatePersonRequest,
    ): GoogleDataResponse<PersonResponse> {
        val actor = actorContextResolver.currentIdentity().subject
        val output =
            registrationService.registerPerson(
                RegisterPersonInput(
                    fullName = request.fullName,
                    cpf = request.cpf,
                    birthDate = request.birthDate,
                    guardianPersonId = request.guardianPersonId,
                    guardianVerified = request.guardianVerified,
                    initialEmail = request.initialEmail,
                    initialPhoneE164 = request.initialPhoneE164,
                    clientId = request.clientId,
                    journeyType = request.journeyType,
                    channel = request.channel,
                    consentPurpose = request.consentPurpose,
                    actorId = actor,
                ),
            )
        return GoogleDataResponse(data = output.toResponse())
    }

    @GetMapping("/{personId}")
    fun getPerson(
        @PathVariable personId: UUID,
    ): GoogleDataResponse<PersonResponse> =
        GoogleDataResponse(data = registrationService.findById(personId).toResponse())

    @GetMapping
    fun listPeople(
        @PageableDefault(size = DEFAULT_PAGE_SIZE) pageable: Pageable,
    ): GooglePageResponse<PersonResponse> =
        GooglePageResponse.from(registrationService.listPeople(pageable).map { it.toResponse() })

    private fun PersonOutput.toResponse(): PersonResponse =
        PersonResponse(
            id = id,
            fullName = fullName,
            cpfHash = cpfHash,
            birthDate = birthDate,
            isMinor = isMinor,
            guardianPersonId = guardianPersonId,
            status = status,
            journeyVariant = journeyVariant,
            journeyMode = journeyMode,
            journeySteps = journeySteps,
            contactsSynced = contactsSynced,
            createdAt = createdAt,
        )

    companion object {
        private const val DEFAULT_PAGE_SIZE = 20
    }
}
