package jpfdantas.contactpoints.address.internal

data class CepLookupResponse(
    val postalCode: String,
    val street: String,
    val neighborhood: String,
    val city: String,
    val state: String,
)
