package jpfdantas.people.registration.internal

import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class PersonResponse(
    val id: UUID,
    val fullName: String,
    val cpfHash: String,
    val birthDate: LocalDate,
    val isMinor: Boolean,
    val guardianPersonId: UUID?,
    val status: String,
    val journeyVariant: String? = null,
    val journeyMode: String? = null,
    val journeySteps: List<String> = emptyList(),
    val contactsSynced: Boolean? = null,
    val createdAt: Instant,
)
