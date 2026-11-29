package jpfdantas.contactpoints.phone.internal

import java.time.Instant
import java.util.UUID

data class PhoneResponse(
    val id: UUID,
    val personId: UUID,
    val e164Number: String,
    val channel: String,
    val verified: Boolean,
    val status: String,
    val createdAt: Instant,
)
