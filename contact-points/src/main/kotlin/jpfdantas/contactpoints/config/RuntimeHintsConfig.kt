package jpfdantas.contactpoints.config

import jpfdantas.contactpoints.common.ContactPointsAnonymizationResponse
import jpfdantas.contactpoints.common.ErrorBody
import jpfdantas.contactpoints.common.FieldErrorDetail
import jpfdantas.contactpoints.common.GoogleDataResponse
import jpfdantas.contactpoints.common.GoogleErrorResponse
import jpfdantas.contactpoints.common.GooglePageResponse
import jpfdantas.contactpoints.common.PageData
import org.springframework.aot.hint.MemberCategory
import org.springframework.aot.hint.RuntimeHints
import org.springframework.aot.hint.RuntimeHintsRegistrar
import org.springframework.aot.hint.TypeReference
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.ImportRuntimeHints

/**
 * Registers GraalVM AOT reflection hints for shared DTO wrappers, domain DTOs, and dynamic config classes (ADR-009).
 */
@Configuration
@ImportRuntimeHints(RuntimeHintsConfig.ContactPointsRuntimeHints::class)
class RuntimeHintsConfig {
    class ContactPointsRuntimeHints : RuntimeHintsRegistrar {
        override fun registerHints(
            hints: RuntimeHints,
            classLoader: ClassLoader?,
        ) {
            listOf(
                GoogleDataResponse::class.java,
                GooglePageResponse::class.java,
                PageData::class.java,
                GoogleErrorResponse::class.java,
                ErrorBody::class.java,
                FieldErrorDetail::class.java,
                ContactPointsAnonymizationResponse::class.java,
                TechnicalConfig::class.java,
                TechnicalConfig.HttpProperties::class.java,
                TechnicalConfig.ValidationProperties::class.java,
            ).forEach { type ->
                hints.reflection().registerType(type, *MemberCategory.entries.toTypedArray())
            }
            listOf(
                "jpfdantas.contactpoints.address.CreateAddressRequest",
                "jpfdantas.contactpoints.address.AddressResponse",
                "jpfdantas.contactpoints.address.CepLookupResponse",
                "jpfdantas.contactpoints.phone.CreatePhoneRequest",
                "jpfdantas.contactpoints.phone.PhoneResponse",
                "jpfdantas.contactpoints.email.CreateEmailRequest",
                "jpfdantas.contactpoints.email.EmailResponse",
            ).forEach { typeName ->
                hints.reflection().registerType(
                    TypeReference.of(typeName),
                    *MemberCategory.entries.toTypedArray(),
                )
            }
        }
    }
}
