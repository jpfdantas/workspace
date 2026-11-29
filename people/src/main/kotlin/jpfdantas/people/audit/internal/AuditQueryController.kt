package jpfdantas.people.audit.internal

import jpfdantas.people.audit.AuditService
import jpfdantas.people.common.GooglePageResponse
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/v1/people/{personId}/audit")
class AuditQueryController(
    private val auditService: AuditService,
) {
    @GetMapping
    fun listAuditTrail(
        @PathVariable personId: UUID,
        @PageableDefault(size = DEFAULT_PAGE_SIZE) pageable: Pageable,
    ): GooglePageResponse<AuditTrailResponse> =
        GooglePageResponse.from(
            auditService.listByPerson(personId, pageable).map {
                AuditTrailResponse(
                    id = it.id,
                    eventType = it.eventType,
                    personId = it.personId,
                    subjectHash = it.subjectHash,
                    actorId = it.actorId,
                    metadata = it.metadata,
                    occurredAt = it.occurredAt,
                )
            },
        )

    companion object {
        private const val DEFAULT_PAGE_SIZE = 20
    }
}
