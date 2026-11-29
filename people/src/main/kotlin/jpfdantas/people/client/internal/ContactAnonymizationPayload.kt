package jpfdantas.people.client.internal

import java.util.UUID

data class ContactAnonymizationPayload(
    val personId: UUID,
    val anonymizedCount: Int,
)
