package jpfdantas.contactpoints.address

import org.springframework.data.domain.Pageable
import java.util.UUID

data class ListAddressesInput(
    val personId: UUID,
    val pageable: Pageable,
)
