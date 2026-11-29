package jpfdantas.contactpoints.address.internal

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface AddressRepository : JpaRepository<AddressEntity, UUID> {
    fun findAllByPersonIdAndStatus(
        personId: UUID,
        status: String,
        pageable: Pageable,
    ): Page<AddressEntity>

    fun findAllByPersonId(personId: UUID): List<AddressEntity>
}
