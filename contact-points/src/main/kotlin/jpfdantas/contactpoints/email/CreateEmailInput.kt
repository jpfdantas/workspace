package jpfdantas.contactpoints.email

import jpfdantas.contactpoints.common.ActorIdentity
import java.util.UUID

data class CreateEmailInput(
    val personId: UUID,
    val emailAddress: String,
    val identity: ActorIdentity,
)
