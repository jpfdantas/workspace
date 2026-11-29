package jpfdantas.contactpoints.phone.internal

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface PhoneRepository : JpaRepository<PhoneEntity, UUID> {
    fun findAllByPersonIdAndStatus(
        personId: UUID,
        status: String,
        pageable: Pageable,
    ): Page<PhoneEntity>

    fun findAllByPersonId(personId: UUID): List<PhoneEntity>
}
