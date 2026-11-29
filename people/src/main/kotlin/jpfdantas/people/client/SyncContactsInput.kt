package jpfdantas.people.client

import java.util.UUID

data class SyncContactsInput(
    val personId: UUID,
    val email: String? = null,
    val phoneE164: String? = null,
)
