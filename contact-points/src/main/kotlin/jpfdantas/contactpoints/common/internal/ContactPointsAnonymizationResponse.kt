package jpfdantas.contactpoints.common.internal

import java.time.Instant
import java.util.UUID

data class ContactPointsAnonymizationResponse(
    val personId: UUID,
    val anonymizedCount: Int,
    val anonymizedAt: Instant,
)
