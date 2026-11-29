package jpfdantas.contactpoints.address.internal

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.util.UUID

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
