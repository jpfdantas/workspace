package jpfdantas.contactpoints.phone

import jpfdantas.contactpoints.common.ActorIdentity
import java.util.UUID

data class CreatePhoneInput(
    val personId: UUID,
    val e164Number: String,
    val channel: String = "SMS",
    val identity: ActorIdentity,
)
