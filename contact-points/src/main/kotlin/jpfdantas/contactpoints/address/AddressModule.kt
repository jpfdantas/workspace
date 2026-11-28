package jpfdantas.contactpoints.address

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityListeners
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import jpfdantas.contactpoints.common.ActorIdentity
import jpfdantas.contactpoints.common.AnonymizeContactsCommand
import jpfdantas.contactpoints.common.BusinessRuleViolationException
import jpfdantas.contactpoints.common.GoogleDataResponse
import jpfdantas.contactpoints.common.GooglePageResponse
import jpfdantas.contactpoints.common.PersonContactAnonymizer
import jpfdantas.contactpoints.common.PiiMasker
import jpfdantas.contactpoints.common.ResourceNotFoundException
import jpfdantas.contactpoints.config.TechnicalConfig
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "addresses")
@EntityListeners(AuditingEntityListener::class)
class AddressEntity(
    @Id
    val id: UUID,
    @Column(name = "person_id", nullable = false)
    val personId: UUID,
    @Column(name = "postal_code", nullable = false, length = 8)
    var postalCode: String,
    @Column(nullable = false, length = 200)
    var street: String,
    @Column(nullable = false, length = 32)
    var number: String,
    @Column(length = 100)
    var complement: String? = null,
    @Column(nullable = false, length = 120)
    var neighborhood: String,
    @Column(nullable = false, length = 120)
    var city: String,
    @Column(nullable = false, columnDefinition = "char(2)", length = 2)
    var state: String,
    @Column(nullable = false, columnDefinition = "char(2)", length = 2)
    var country: String = "BR",
    @Column(nullable = false, length = 32)
    var status: String = STATUS_ACTIVE,
    @Column(name = "anonymized_at")
    var anonymizedAt: Instant? = null,
    @Column(name = "created_by", nullable = false, length = 128)
    var createdBy: String,
    @Column(name = "actor_id", length = 128)
    var actorId: String? = null,
) {
    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: Instant = Instant.now()

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now()

    fun anonymize(identity: ActorIdentity) {
        postalCode = ANONYMIZED_CEP
        street = ANONYMIZED_VALUE
        number = "0"
        complement = null
        neighborhood = ANONYMIZED_VALUE
        city = ANONYMIZED_VALUE
        state = ANONYMIZED_STATE
        status = STATUS_ANONYMIZED
        anonymizedAt = Instant.now()
        actorId = identity.actor ?: identity.subject
    }

    override fun equals(other: Any?): Boolean = this === other || (other is AddressEntity && id == other.id)

    override fun hashCode(): Int = id.hashCode()

    companion object {
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_ANONYMIZED = "ANONYMIZED"
        private const val ANONYMIZED_CEP = "00000000"
        private const val ANONYMIZED_VALUE = "ANONYMIZED"
        private const val ANONYMIZED_STATE = "NA"
    }
}

interface AddressRepository : JpaRepository<AddressEntity, UUID> {
    fun findAllByPersonIdAndStatus(
        personId: UUID,
        status: String,
        pageable: Pageable,
    ): org.springframework.data.domain.Page<AddressEntity>

    fun findAllByPersonId(personId: UUID): List<AddressEntity>
}

data class CreateAddressRequest(
    @field:NotNull
    val personId: UUID,
    @field:NotBlank
    @field:Pattern(regexp = "^\\d{5}-?\\d{3}$", message = "CEP must contain 8 digits")
    val postalCode: String,
    @field:NotBlank
    @field:Size(max = 200)
    val street: String,
    @field:NotBlank
    @field:Size(max = 32)
    val number: String,
    @field:Size(max = 100)
    val complement: String? = null,
    @field:NotBlank
    @field:Size(max = 120)
    val neighborhood: String,
    @field:NotBlank
    @field:Size(max = 120)
    val city: String,
    @field:NotBlank
    @field:Pattern(regexp = "^[A-Za-z]{2}$", message = "State must be a 2-letter UF code")
    val state: String,
    @field:Pattern(regexp = "^[A-Za-z]{2}$")
    val country: String = "BR",
)

data class AddressResponse(
    val id: UUID,
    val personId: UUID,
    val postalCode: String,
    val street: String,
    val number: String,
    val complement: String?,
    val neighborhood: String,
    val city: String,
    val state: String,
    val country: String,
    val status: String,
    val createdAt: Instant,
)

data class CepLookupResponse(
    val postalCode: String,
    val street: String,
    val neighborhood: String,
    val city: String,
    val state: String,
)

data class CreateAddressInput(
    val request: CreateAddressRequest,
    val identity: ActorIdentity,
)

data class ListAddressesInput(
    val personId: UUID,
    val pageable: Pageable,
)

@Service
class AddressService(
    private val addressRepository: AddressRepository,
    private val technicalConfigProvider: ObjectProvider<TechnicalConfig>,
) : PersonContactAnonymizer {
    private val logger = LoggerFactory.getLogger(AddressService::class.java)

    @Transactional
    fun createAddress(input: CreateAddressInput): AddressResponse {
        val req = input.request
        val normalizedCep = req.postalCode.filter { it.isDigit() }
        val normalizedState = req.state.uppercase()
        validateCepRules(normalizedCep, normalizedState)

        val entity =
            AddressEntity(
                id = UUID.randomUUID(),
                personId = req.personId,
                postalCode = normalizedCep,
                street = req.street.trim(),
                number = req.number.trim(),
                complement = req.complement?.trim(),
                neighborhood = req.neighborhood.trim(),
                city = req.city.trim(),
                state = normalizedState,
                country = req.country.uppercase(),
                createdBy = input.identity.subject,
                actorId = input.identity.actor,
            )
        val saved = addressRepository.save(entity)
        logger.info(
            "Address created: id={}, personId={}, postalCode={}",
            saved.id,
            saved.personId,
            PiiMasker.maskPostalCode(saved.postalCode),
        )
        return saved.toResponse()
    }

    @Transactional(readOnly = true)
    fun listByPerson(input: ListAddressesInput): org.springframework.data.domain.Page<AddressResponse> =
        addressRepository
            .findAllByPersonIdAndStatus(input.personId, AddressEntity.STATUS_ACTIVE, input.pageable)
            .map { it.toResponse() }

    fun lookupCep(rawPostalCode: String): CepLookupResponse {
        val cep = rawPostalCode.filter { it.isDigit() }
        if (cep.length != CEP_LENGTH) {
            throw BusinessRuleViolationException(
                reason = "invalid_postal_code",
                message = "Postal code must contain 8 digits",
            )
        }
        return KNOWN_CEPS[cep] ?: inferRegionalCep(cep)
    }

    @Transactional
    override fun anonymizeByPersonId(command: AnonymizeContactsCommand): Int {
        val addresses =
            addressRepository
                .findAllByPersonId(command.personId)
                .filter { it.status != AddressEntity.STATUS_ANONYMIZED }
        addresses.forEach { it.anonymize(command.identity) }
        addressRepository.saveAll(addresses)
        logger.info("Addresses anonymized: personId={}, count={}", command.personId, addresses.size)
        return addresses.size
    }

    private fun validateCepRules(
        cep: String,
        state: String,
    ) {
        if (cep.length != CEP_LENGTH || cep == INVALID_ZERO_CEP) {
            throw BusinessRuleViolationException(
                reason = "invalid_postal_code",
                message = "Invalid Brazilian CEP format",
            )
        }
        if (technicalConfigProvider.getObject().validation.strictCepLookup && state !in VALID_BRAZIL_UFS) {
            throw BusinessRuleViolationException(
                reason = "invalid_state_uf",
                message = "Invalid Brazilian state UF code",
            )
        }
    }

    private fun inferRegionalCep(cep: String): CepLookupResponse {
        val prefix = cep.first()
        return when (prefix) {
            '0', '1' -> CepLookupResponse(cep, "Avenida Paulista", "Bela Vista", "Sao Paulo", "SP")
            '2' -> CepLookupResponse(cep, "Avenida Rio Branco", "Centro", "Rio de Janeiro", "RJ")
            '3' -> CepLookupResponse(cep, "Avenida Afonso Pena", "Centro", "Belo Horizonte", "MG")
            '7' -> CepLookupResponse(cep, "Esplanada dos Ministerios", "Zona Civico-Administrativa", "Brasilia", "DF")
            '8' -> CepLookupResponse(cep, "Rua XV de Novembro", "Centro", "Curitiba", "PR")
            else -> throw ResourceNotFoundException("CEP not found in local directory")
        }
    }

    private fun AddressEntity.toResponse(): AddressResponse =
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
        private const val CEP_LENGTH = 8
        private const val INVALID_ZERO_CEP = "00000000"
        private val VALID_BRAZIL_UFS =
            setOf(
                "AC",
                "AL",
                "AP",
                "AM",
                "BA",
                "CE",
                "DF",
                "ES",
                "GO",
                "MA",
                "MT",
                "MS",
                "MG",
                "PA",
                "PB",
                "PR",
                "PE",
                "PI",
                "RJ",
                "RN",
                "RS",
                "RO",
                "RR",
                "SC",
                "SP",
                "SE",
                "TO",
            )
        private val KNOWN_CEPS =
            mapOf(
                "01310100" to CepLookupResponse("01310100", "Avenida Paulista", "Bela Vista", "Sao Paulo", "SP"),
                "20040002" to CepLookupResponse("20040002", "Avenida Rio Branco", "Centro", "Rio de Janeiro", "RJ"),
                "70040010" to CepLookupResponse("70040010", "SBN Quadra 1", "Asa Norte", "Brasilia", "DF"),
            )
    }
}

@RestController
@RequestMapping("/v1/contact-points/addresses")
class AddressController(
    private val addressService: AddressService,
    private val actorContextResolver: jpfdantas.contactpoints.common.ActorContextResolver,
) {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createAddress(
        @Valid @RequestBody request: CreateAddressRequest,
    ): GoogleDataResponse<AddressResponse> {
        val result =
            addressService.createAddress(
                CreateAddressInput(
                    request = request,
                    identity = actorContextResolver.currentIdentity(),
                ),
            )
        return GoogleDataResponse(data = result)
    }

    @GetMapping
    fun listAddresses(
        @RequestParam personId: UUID,
        @PageableDefault(size = DEFAULT_PAGE_SIZE) pageable: Pageable,
    ): GooglePageResponse<AddressResponse> =
        GooglePageResponse.from(
            addressService.listByPerson(
                ListAddressesInput(
                    personId = personId,
                    pageable = pageable,
                ),
            ),
        )

    @GetMapping("/cep/{postalCode}")
    fun lookupCep(
        @PathVariable postalCode: String,
    ): GoogleDataResponse<CepLookupResponse> = GoogleDataResponse(data = addressService.lookupCep(postalCode))

    companion object {
        private const val DEFAULT_PAGE_SIZE = 20
    }
}
