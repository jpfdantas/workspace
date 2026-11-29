package jpfdantas.contactpoints.address.internal

import java.time.Instant
import java.util.UUID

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
