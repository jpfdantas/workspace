package jpfdantas.people.consent

import org.springframework.data.domain.Pageable
import java.util.UUID

data class ListConsentsInput(
    val personId: UUID,
    val pageable: Pageable,
)
