package jpfdantas.contactpoints.phone

import java.time.Instant
import java.util.UUID

data class PhoneOutput(
    val id: UUID,
    val personId: UUID,
    val e164Number: String,
    val channel: String,
    val verified: Boolean,
    val status: String,
    val createdAt: Instant,
)
