package jpfdantas.people.audit.internal

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface JourneyTelemetryEventRepository : JpaRepository<JourneyTelemetryEventEntity, UUID>
