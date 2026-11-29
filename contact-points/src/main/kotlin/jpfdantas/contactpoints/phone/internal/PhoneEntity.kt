package jpfdantas.contactpoints.phone.internal

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityListeners
import jakarta.persistence.Id
import jakarta.persistence.Table
import jpfdantas.contactpoints.common.ActorIdentity
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "phones")
@EntityListeners(AuditingEntityListener::class)
class PhoneEntity(
    @Id
    val id: UUID,
    @Column(name = "person_id", nullable = false)
    val personId: UUID,
    @Column(name = "e164_number", nullable = false, length = 20)
    var e164Number: String,
    @Column(nullable = false, length = 32)
    var channel: String,
    @Column(nullable = false)
    var verified: Boolean = false,
    @Column(nullable = false, length = 32)
    var status: String = STATUS_ACTIVE,
    @Column(name = "anonymized_at")
    var anonymizedAt: Instant? = null,
    @Column(name = "created_by", nullable = false, length = 128)
    var createdBy: String,
    @Column(name = "actor_id", length = 128)
    var actorId: String? = null,
) {
    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: Instant = Instant.now()

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now()

    fun anonymize(identity: ActorIdentity) {
        e164Number = ANONYMIZED_NUMBER
        verified = false
        status = STATUS_ANONYMIZED
        anonymizedAt = Instant.now()
        actorId = identity.actor ?: identity.subject
    }

    override fun equals(other: Any?): Boolean = this === other || (other is PhoneEntity && id == other.id)

    override fun hashCode(): Int = id.hashCode()

    companion object {
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_ANONYMIZED = "ANONYMIZED"
        private const val ANONYMIZED_NUMBER = "+0000000000"
    }
}
