package jpfdantas.people.anonymization.internal

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "anonymization_requests")
class AnonymizationRequestEntity(
    @Id
    val id: UUID,
    @Column(name = "person_id", nullable = false)
    val personId: UUID,
    @Column(name = "subject_hash", nullable = false, length = 128)
    val subjectHash: String,
    @Column(nullable = false, length = 32)
    var status: String,
    @Column(name = "contact_points_propagated", nullable = false)
    var contactPointsPropagated: Boolean,
    @Column(name = "requested_at", nullable = false)
    val requestedAt: Instant,
    @Column(name = "completed_at")
    var completedAt: Instant? = null,
    @Column(name = "requested_by", nullable = false, length = 128)
    val requestedBy: String,
) {
    override fun equals(other: Any?): Boolean =
        this === other || (other is AnonymizationRequestEntity && id == other.id)

    override fun hashCode(): Int = id.hashCode()

    companion object {
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_PENDING_PROPAGATION = "PENDING_PROPAGATION"
    }
}
