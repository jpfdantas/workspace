package jpfdantas.contactpoints.email

import java.time.Instant
import java.util.UUID

data class EmailOutput(
    val id: UUID,
    val personId: UUID,
    val emailAddress: String,
    val verified: Boolean,
    val status: String,
    val createdAt: Instant,
)
