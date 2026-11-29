package jpfdantas.contactpoints.address

data class CepLookupOutput(
    val postalCode: String,
    val street: String,
    val neighborhood: String,
    val city: String,
    val state: String,
)
