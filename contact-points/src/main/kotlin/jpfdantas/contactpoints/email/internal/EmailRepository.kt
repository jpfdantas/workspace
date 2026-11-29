package jpfdantas.contactpoints.email.internal

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface EmailRepository : JpaRepository<EmailEntity, UUID> {
    fun findAllByPersonIdAndStatus(
        personId: UUID,
        status: String,
        pageable: Pageable,
    ): Page<EmailEntity>

    fun findAllByPersonId(personId: UUID): List<EmailEntity>
}
