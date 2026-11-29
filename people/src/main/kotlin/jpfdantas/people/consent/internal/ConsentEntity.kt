package jpfdantas.people.consent.internal

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "consents")
class ConsentEntity(
    @Id
    val id: UUID,
    @Column(name = "person_id", nullable = false)
    val personId: UUID,
    @Column(nullable = false, length = 100)
    val purpose: String,
    @Column(name = "legal_basis", nullable = false, length = 64)
    val legalBasis: String,
    @Column(nullable = false)
    var granted: Boolean,
    @Column(name = "guardian_verified", nullable = false)
    val guardianVerified: Boolean = false,
    @Column(name = "granted_at", nullable = false)
    val grantedAt: Instant,
    @Column(name = "revoked_at")
    var revokedAt: Instant? = null,
    @Column(name = "created_by", nullable = false, length = 128)
    val createdBy: String,
) {
    fun revoke() {
        granted = false
        revokedAt = Instant.now()
    }

    override fun equals(other: Any?): Boolean = this === other || (other is ConsentEntity && id == other.id)

    override fun hashCode(): Int = id.hashCode()
}
