package jpfdantas.contactpoints.address

import jpfdantas.contactpoints.common.ActorIdentity
import java.util.UUID

data class CreateAddressInput(
    val personId: UUID,
    val postalCode: String,
    val street: String,
    val number: String,
    val complement: String? = null,
    val neighborhood: String,
    val city: String,
    val state: String,
    val country: String = "BR",
    val identity: ActorIdentity,
)
