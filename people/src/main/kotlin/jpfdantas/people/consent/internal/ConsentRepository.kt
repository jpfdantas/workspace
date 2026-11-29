package jpfdantas.people.consent.internal

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface ConsentRepository : JpaRepository<ConsentEntity, UUID> {
    fun findAllByPersonId(
        personId: UUID,
        pageable: Pageable,
    ): Page<ConsentEntity>

    fun findAllByPersonIdAndGrantedTrue(personId: UUID): List<ConsentEntity>
}
