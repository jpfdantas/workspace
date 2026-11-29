package jpfdantas.contactpoints.common

import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.stereotype.Component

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
