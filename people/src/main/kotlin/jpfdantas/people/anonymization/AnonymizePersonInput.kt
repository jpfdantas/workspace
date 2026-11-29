package jpfdantas.people.anonymization

import java.util.UUID

data class AnonymizePersonInput(
    val personId: UUID,
    val actorId: String,
)
