package jpfdantas.contactpoints.phone.internal

import jakarta.validation.Valid
import jpfdantas.contactpoints.common.ActorContextResolver
import jpfdantas.contactpoints.common.GoogleDataResponse
import jpfdantas.contactpoints.common.GooglePageResponse
import jpfdantas.contactpoints.phone.CreatePhoneInput
import jpfdantas.contactpoints.phone.ListPhonesInput
import jpfdantas.contactpoints.phone.PhoneOutput
import jpfdantas.contactpoints.phone.PhoneService
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/v1/contact-points/phones")
class PhoneController(
    private val phoneService: PhoneService,
    private val actorContextResolver: ActorContextResolver,
) {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createPhone(
        @Valid @RequestBody request: CreatePhoneRequest,
    ): GoogleDataResponse<PhoneResponse> {
        val result =
            phoneService.createPhone(
                CreatePhoneInput(
                    personId = request.personId,
                    e164Number = request.e164Number,
                    channel = request.channel,
                    identity = actorContextResolver.currentIdentity(),
                ),
            )
        return GoogleDataResponse(data = result.toResponse())
    }

    @GetMapping
    fun listPhones(
        @RequestParam personId: UUID,
        @PageableDefault(size = DEFAULT_PAGE_SIZE) pageable: Pageable,
    ): GooglePageResponse<PhoneResponse> =
        GooglePageResponse.from(
            phoneService
                .listByPerson(
                    ListPhonesInput(
                        personId = personId,
                        pageable = pageable,
                    ),
                ).map { it.toResponse() },
        )

    private fun PhoneOutput.toResponse(): PhoneResponse =
        PhoneResponse(
            id = id,
            personId = personId,
            e164Number = e164Number,
            channel = channel,
            verified = verified,
            status = status,
            createdAt = createdAt,
        )

    companion object {
        private const val DEFAULT_PAGE_SIZE = 20
    }
}
