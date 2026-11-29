package jpfdantas.contactpoints.email

import org.springframework.data.domain.Pageable
import java.util.UUID

data class ListEmailsInput(
    val personId: UUID,
    val pageable: Pageable,
)
