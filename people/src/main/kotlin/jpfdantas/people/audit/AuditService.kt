package jpfdantas.people.audit

import jpfdantas.people.audit.internal.AuditTrailRepository
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class AuditService(
    private val auditTrailRepository: AuditTrailRepository,
) {
    @Transactional(readOnly = true)
    fun listByPerson(
        personId: UUID,
        pageable: Pageable,
    ): Page<AuditTrailOutput> =
        auditTrailRepository.findAllByPersonIdOrderByOccurredAtDesc(personId, pageable).map {
            AuditTrailOutput(
                id = it.id,
                eventType = it.eventType,
                personId = it.personId,
                subjectHash = it.subjectHash,
                actorId = it.actorId,
                metadata = it.metadata,
                occurredAt = it.occurredAt,
            )
        }
}
