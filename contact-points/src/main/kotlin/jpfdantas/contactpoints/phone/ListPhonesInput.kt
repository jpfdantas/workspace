package jpfdantas.contactpoints.phone

import org.springframework.data.domain.Pageable
import java.util.UUID

data class ListPhonesInput(
    val personId: UUID,
    val pageable: Pageable,
)
