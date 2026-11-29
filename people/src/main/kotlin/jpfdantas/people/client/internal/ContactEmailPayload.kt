package jpfdantas.people.client.internal

import java.util.UUID

data class ContactEmailPayload(
    val personId: UUID,
    val emailAddress: String,
)
