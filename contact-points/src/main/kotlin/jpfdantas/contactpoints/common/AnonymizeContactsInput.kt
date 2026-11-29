package jpfdantas.contactpoints.common

import java.util.UUID

data class AnonymizeContactsInput(
    val personId: UUID,
    val identity: ActorIdentity,
)
