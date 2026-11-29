package jpfdantas.contactpoints.address

import jpfdantas.contactpoints.address.internal.AddressEntity
import jpfdantas.contactpoints.address.internal.AddressRepository
import jpfdantas.contactpoints.common.AnonymizeContactsInput
import jpfdantas.contactpoints.common.BusinessRuleViolationException
import jpfdantas.contactpoints.common.PersonContactAnonymizer
import jpfdantas.contactpoints.common.PiiMasker
import jpfdantas.contactpoints.common.ResourceNotFoundException
import jpfdantas.contactpoints.config.TechnicalConfig
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.data.domain.Page
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class AddressService(
    private val addressRepository: AddressRepository,
    private val technicalConfigProvider: ObjectProvider<TechnicalConfig>,
) : PersonContactAnonymizer {
    private val logger = LoggerFactory.getLogger(AddressService::class.java)

    @Transactional
    fun createAddress(input: CreateAddressInput): AddressOutput {
        val normalizedCep = input.postalCode.filter { it.isDigit() }
        val normalizedState = input.state.uppercase()
        validateCepRules(normalizedCep, normalizedState)

        val entity =
            AddressEntity(
                id = UUID.randomUUID(),
                personId = input.personId,
                postalCode = normalizedCep,
                street = input.street.trim(),
                number = input.number.trim(),
                complement = input.complement?.trim(),
                neighborhood = input.neighborhood.trim(),
                city = input.city.trim(),
                state = normalizedState,
                country = input.country.uppercase(),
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
        return saved.toOutput()
    }

    @Transactional(readOnly = true)
    fun listByPerson(input: ListAddressesInput): Page<AddressOutput> =
        addressRepository
            .findAllByPersonIdAndStatus(input.personId, AddressEntity.STATUS_ACTIVE, input.pageable)
            .map { it.toOutput() }

    fun lookupCep(rawPostalCode: String): CepLookupOutput {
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
    override fun anonymizeByPersonId(input: AnonymizeContactsInput): Int {
        val addresses =
            addressRepository
                .findAllByPersonId(input.personId)
                .filter { it.status != AddressEntity.STATUS_ANONYMIZED }
        addresses.forEach { it.anonymize(input.identity) }
        addressRepository.saveAll(addresses)
        logger.info("Addresses anonymized: personId={}, count={}", input.personId, addresses.size)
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

    private fun inferRegionalCep(cep: String): CepLookupOutput {
        val prefix = cep.first()
        return when (prefix) {
            '0', '1' -> CepLookupOutput(cep, "Avenida Paulista", "Bela Vista", "Sao Paulo", "SP")
            '2' -> CepLookupOutput(cep, "Avenida Rio Branco", "Centro", "Rio de Janeiro", "RJ")
            '3' -> CepLookupOutput(cep, "Avenida Afonso Pena", "Centro", "Belo Horizonte", "MG")
            '7' -> CepLookupOutput(cep, "Esplanada dos Ministerios", "Zona Civico-Administrativa", "Brasilia", "DF")
            '8' -> CepLookupOutput(cep, "Rua XV de Novembro", "Centro", "Curitiba", "PR")
            else -> throw ResourceNotFoundException("CEP not found in local directory")
        }
    }

    private fun AddressEntity.toOutput(): AddressOutput =
        AddressOutput(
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
                "01310100" to CepLookupOutput("01310100", "Avenida Paulista", "Bela Vista", "Sao Paulo", "SP"),
                "20040002" to CepLookupOutput("20040002", "Avenida Rio Branco", "Centro", "Rio de Janeiro", "RJ"),
                "70040010" to CepLookupOutput("70040010", "SBN Quadra 1", "Asa Norte", "Brasilia", "DF"),
            )
    }
}
