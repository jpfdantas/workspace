package jpfdantas.people.anonymization.internal

import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface AnonymizationRequestRepository : JpaRepository<AnonymizationRequestEntity, UUID> {
    fun findAllByStatusOrderByRequestedAtAsc(
        status: String,
        pageable: Pageable,
    ): List<AnonymizationRequestEntity>
}
