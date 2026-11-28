package jpfdantas.people.common

import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.stereotype.Component

data class ActorIdentity(
    val subject: String,
    val actor: String?,
)

/**
 * Resolves the authenticated principal (`sub`) and optional acting party (`azp`) from Spring Security context.
 */
@Component
class ActorContextResolver {
    fun currentIdentity(): ActorIdentity {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication is JwtAuthenticationToken) {
            val jwt = authentication.token
            val subject = jwt.subject ?: authentication.name
            val actor = jwt.getClaimAsString("azp") ?: jwt.getClaimAsString("client_id")
            return ActorIdentity(subject = subject, actor = actor)
        }
        return ActorIdentity(subject = authentication?.name ?: "system", actor = null)
    }
}
