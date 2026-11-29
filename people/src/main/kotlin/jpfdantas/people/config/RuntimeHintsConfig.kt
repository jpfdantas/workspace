package jpfdantas.people.config

import jpfdantas.people.common.GoogleDataResponse
import jpfdantas.people.common.GoogleErrorResponse
import jpfdantas.people.common.GooglePageResponse
import jpfdantas.people.config.internal.CachedExchangedToken
import org.springframework.aot.hint.MemberCategory
import org.springframework.aot.hint.RuntimeHints
import org.springframework.aot.hint.RuntimeHintsRegistrar
import org.springframework.aot.hint.TypeReference
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.ImportRuntimeHints

/**
 * Registers GraalVM AOT resource hints (Redis Lua scripts) and reflection hints (ADR-009, ADR-014, ADR-016).
 */
@Configuration
@ImportRuntimeHints(RuntimeHintsConfig.PeopleRuntimeHints::class)
class RuntimeHintsConfig {
    class PeopleRuntimeHints : RuntimeHintsRegistrar {
        override fun registerHints(
            hints: RuntimeHints,
            classLoader: ClassLoader?,
        ) {
            hints.resources().registerPattern("scripts/*.lua")
            listOf(
                GoogleDataResponse::class.java,
                GooglePageResponse::class.java,
                GooglePageResponse.PageData::class.java,
                GoogleErrorResponse::class.java,
                GoogleErrorResponse.ErrorBody::class.java,
                GoogleErrorResponse.ErrorBody.FieldErrorDetail::class.java,
                CachedExchangedToken::class.java,
                TechnicalConfig::class.java,
                TechnicalConfig.HttpProperties::class.java,
                TechnicalConfig.CircuitBreakerProperties::class.java,
                TechnicalConfig.RateLimitProperties::class.java,
            ).forEach { type ->
                hints.reflection().registerType(type, *MemberCategory.entries.toTypedArray())
            }
            listOf(
                "jpfdantas.people.client.internal.ContactEmailPayload",
                "jpfdantas.people.client.internal.ContactPhonePayload",
                "jpfdantas.people.client.internal.ContactPointCreatedPayload",
                "jpfdantas.people.client.internal.ContactAnonymizationPayload",
                "jpfdantas.people.journey.JourneyDecisionOutput",
                "jpfdantas.people.journey.JourneyDecisionOutput\$ExecutionPlan",
                "jpfdantas.people.journey.JourneyTelemetryEvent",
                "jpfdantas.people.journey.JourneyService\$JourneyFlagPayload",
                "jpfdantas.people.registration.internal.CreatePersonRequest",
                "jpfdantas.people.registration.internal.PersonResponse",
                "jpfdantas.people.registration.PersonCreatedEvent",
                "jpfdantas.people.consent.internal.GrantConsentRequest",
                "jpfdantas.people.consent.internal.ConsentResponse",
                "jpfdantas.people.consent.ConsentGrantedEvent",
                "jpfdantas.people.consent.ConsentRevokedEvent",
                "jpfdantas.people.anonymization.internal.AnonymizationResponse",
                "jpfdantas.people.anonymization.PersonAnonymizedEvent",
                "jpfdantas.people.audit.internal.AuditTrailResponse",
            ).forEach { typeName ->
                hints.reflection().registerType(
                    TypeReference.of(typeName),
                    *MemberCategory.entries.toTypedArray(),
                )
            }
        }
    }
}
