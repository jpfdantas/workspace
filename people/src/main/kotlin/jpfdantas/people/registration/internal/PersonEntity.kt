package jpfdantas.people.registration.internal

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityListeners
import jakarta.persistence.Id
import jakarta.persistence.Table
import jpfdantas.people.common.PiiMasker
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@Entity
@Table(name = "people")
@EntityListeners(AuditingEntityListener::class)
class PersonEntity(
    @Id
    val id: UUID,
    @Column(name = "full_name", nullable = false, length = 200)
    var fullName: String,
    @Column(name = "cpf_hash", nullable = false, unique = true, length = 128)
    var cpfHash: String,
    @Column(name = "birth_date", nullable = false)
    var birthDate: LocalDate,
    @Column(name = "is_minor", nullable = false)
    var isMinor: Boolean = false,
    @Column(name = "guardian_person_id")
    var guardianPersonId: UUID? = null,
    @Column(nullable = false, length = 32)
    var status: String = STATUS_ACTIVE,
    @Column(name = "anonymized_at")
    var anonymizedAt: Instant? = null,
    @Column(name = "created_by", nullable = false, length = 128)
    var createdBy: String,
    @Column(name = "updated_by", nullable = false, length = 128)
    var updatedBy: String,
) {
    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: Instant = Instant.now()

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now()

    fun anonymize(actorId: String) {
        fullName = ANONYMIZED_NAME
        cpfHash = PiiMasker.sha256Hex("ANON:$id")
        birthDate = ANONYMIZED_BIRTH_DATE
        guardianPersonId = null
        status = STATUS_ANONYMIZED
        anonymizedAt = Instant.now()
        updatedBy = actorId
    }

    override fun equals(other: Any?): Boolean = this === other || (other is PersonEntity && id == other.id)

    override fun hashCode(): Int = id.hashCode()

    companion object {
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_ANONYMIZED = "ANONYMIZED"
        private const val ANONYMIZED_NAME = "ANONYMIZED"
        private val ANONYMIZED_BIRTH_DATE = LocalDate.of(1900, 1, 1)
    }
}
