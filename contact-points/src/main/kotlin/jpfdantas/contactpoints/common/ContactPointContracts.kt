package jpfdantas.contactpoints.common

import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.stereotype.Component
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

data class ActorIdentity(
    val subject: String,
    val actor: String?,
)

data class AnonymizeContactsCommand(
    val personId: UUID,
    val identity: ActorIdentity,
)

/**
 * Polymorphic contract implemented by contact-point domain modules to propagate LGPD Art. 18 anonymization.
 */
interface PersonContactAnonymizer {
    fun anonymizeByPersonId(command: AnonymizeContactsCommand): Int
}

/**
 * Extracts subject (`sub`) and RFC 8693 actor (`act.sub` / `azp`) from the active JWT for LGPD Art. 37 auditing.
 */
@Component
class ActorContextResolver {
    fun currentIdentity(): ActorIdentity {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication is JwtAuthenticationToken) {
            val jwt = authentication.token
            val subject = jwt.subject ?: authentication.name
            val actClaim = jwt.getClaim<Map<*, *>>("act")
            val actor =
                actClaim?.get("sub")?.toString()
                    ?: jwt.getClaimAsString("azp")
                    ?: jwt.getClaimAsString("client_id")
            return ActorIdentity(subject = subject, actor = actor)
        }
        return ActorIdentity(subject = authentication?.name ?: "system", actor = null)
    }
}

data class ContactPointsAnonymizationResponse(
    val personId: UUID,
    val anonymizedCount: Int,
    val anonymizedAt: Instant,
)

/**
 * Coordinates LGPD Art. 18 elimination/anonymization across all contact-point modules for a person.
 */
@RestController
@RequestMapping("/v1/contact-points/people")
class ContactPointAnonymizationController(
    private val anonymizers: List<PersonContactAnonymizer>,
    private val actorContextResolver: ActorContextResolver,
) {
    @DeleteMapping("/{personId}")
    fun anonymizeAllForPerson(
        @PathVariable personId: UUID,
    ): GoogleDataResponse<ContactPointsAnonymizationResponse> {
        val identity = actorContextResolver.currentIdentity()
        val command = AnonymizeContactsCommand(personId = personId, identity = identity)
        val total = anonymizers.sumOf { it.anonymizeByPersonId(command) }
        return GoogleDataResponse(
            data =
                ContactPointsAnonymizationResponse(
                    personId = personId,
                    anonymizedCount = total,
                    anonymizedAt = Instant.now(),
                ),
        )
    }
}
