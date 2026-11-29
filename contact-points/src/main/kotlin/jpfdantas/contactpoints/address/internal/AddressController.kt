package jpfdantas.contactpoints.address.internal

import jakarta.validation.Valid
import jpfdantas.contactpoints.address.AddressOutput
import jpfdantas.contactpoints.address.AddressService
import jpfdantas.contactpoints.address.CreateAddressInput
import jpfdantas.contactpoints.address.ListAddressesInput
import jpfdantas.contactpoints.common.ActorContextResolver
import jpfdantas.contactpoints.common.GoogleDataResponse
import jpfdantas.contactpoints.common.GooglePageResponse
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/v1/contact-points/addresses")
class AddressController(
    private val addressService: AddressService,
    private val actorContextResolver: ActorContextResolver,
) {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createAddress(
        @Valid @RequestBody request: CreateAddressRequest,
    ): GoogleDataResponse<AddressResponse> {
        val result =
            addressService.createAddress(
                CreateAddressInput(
                    personId = request.personId,
                    postalCode = request.postalCode,
                    street = request.street,
                    number = request.number,
                    complement = request.complement,
                    neighborhood = request.neighborhood,
                    city = request.city,
                    state = request.state,
                    country = request.country,
                    identity = actorContextResolver.currentIdentity(),
                ),
            )
        return GoogleDataResponse(data = result.toResponse())
    }

    @GetMapping
    fun listAddresses(
        @RequestParam personId: UUID,
        @PageableDefault(size = DEFAULT_PAGE_SIZE) pageable: Pageable,
    ): GooglePageResponse<AddressResponse> =
        GooglePageResponse.from(
            addressService
                .listByPerson(
                    ListAddressesInput(
                        personId = personId,
                        pageable = pageable,
                    ),
                ).map { it.toResponse() },
        )

    @GetMapping("/cep/{postalCode}")
    fun lookupCep(
        @PathVariable postalCode: String,
    ): GoogleDataResponse<CepLookupResponse> {
        val output = addressService.lookupCep(postalCode)
        return GoogleDataResponse(
            data =
                CepLookupResponse(
                    postalCode = output.postalCode,
                    street = output.street,
                    neighborhood = output.neighborhood,
                    city = output.city,
                    state = output.state,
                ),
        )
    }

    private fun AddressOutput.toResponse(): AddressResponse =
        AddressResponse(
            id = id,
            personId = personId,
            postalCode = postalCode,
            street = street,
            number = number,
            complement = complement,
            neighborhood = neighborhood,
            city = city,
            state = state,
            country = country,
            status = status,
            createdAt = createdAt,
        )

    companion object {
        private const val DEFAULT_PAGE_SIZE = 20
    }
}
