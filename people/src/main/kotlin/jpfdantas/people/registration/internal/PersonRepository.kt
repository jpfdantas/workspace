package jpfdantas.people.registration.internal

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface PersonRepository : JpaRepository<PersonEntity, UUID> {
    fun existsByCpfHash(cpfHash: String): Boolean
}
