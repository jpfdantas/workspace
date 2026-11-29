package jpfdantas.people.consent

import java.time.Instant
import java.util.UUID

data class ConsentOutput(
    val id: UUID,
    val personId: UUID,
    val purpose: String,
    val legalBasis: String,
    val granted: Boolean,
    val guardianVerified: Boolean,
    val grantedAt: Instant,
    val revokedAt: Instant?,
)
