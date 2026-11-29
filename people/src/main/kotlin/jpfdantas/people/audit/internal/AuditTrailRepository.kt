package jpfdantas.people.audit.internal

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface AuditTrailRepository : JpaRepository<AuditTrailEntity, UUID> {
    fun findAllByPersonIdOrderByOccurredAtDesc(
        personId: UUID,
        pageable: Pageable,
    ): Page<AuditTrailEntity>
}
