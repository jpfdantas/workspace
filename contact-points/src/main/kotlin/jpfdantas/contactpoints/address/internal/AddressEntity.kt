package jpfdantas.contactpoints.address.internal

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
@Table(name = "addresses")
@EntityListeners(AuditingEntityListener::class)
class AddressEntity(
    @Id
    val id: UUID,
    @Column(name = "person_id", nullable = false)
    val personId: UUID,
    @Column(name = "postal_code", nullable = false, length = 8)
    var postalCode: String,
    @Column(nullable = false, length = 200)
    var street: String,
    @Column(nullable = false, length = 32)
    var number: String,
    @Column(length = 100)
    var complement: String? = null,
    @Column(nullable = false, length = 120)
    var neighborhood: String,
    @Column(nullable = false, length = 120)
    var city: String,
    @Column(nullable = false, columnDefinition = "char(2)", length = 2)
    var state: String,
    @Column(nullable = false, columnDefinition = "char(2)", length = 2)
    var country: String = "BR",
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
        postalCode = ANONYMIZED_CEP
        street = ANONYMIZED_VALUE
        number = "0"
        complement = null
        neighborhood = ANONYMIZED_VALUE
        city = ANONYMIZED_VALUE
        state = ANONYMIZED_STATE
        status = STATUS_ANONYMIZED
        anonymizedAt = Instant.now()
        actorId = identity.actor ?: identity.subject
    }

    override fun equals(other: Any?): Boolean = this === other || (other is AddressEntity && id == other.id)

    override fun hashCode(): Int = id.hashCode()

    companion object {
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_ANONYMIZED = "ANONYMIZED"
        private const val ANONYMIZED_CEP = "00000000"
        private const val ANONYMIZED_VALUE = "ANONYMIZED"
        private const val ANONYMIZED_STATE = "NA"
    }
}
