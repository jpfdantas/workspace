package jpfdantas.people.client.internal

import java.util.UUID

data class ContactPointCreatedPayload(
    val id: UUID,
    val personId: UUID,
    val status: String,
)
