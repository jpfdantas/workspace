package jpfdantas.people.client.internal

import java.util.UUID

data class ContactPhonePayload(
    val personId: UUID,
    val e164Number: String,
    val channel: String = "SMS",
)
