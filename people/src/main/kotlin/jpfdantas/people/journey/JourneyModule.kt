package jpfdantas.people.journey

import dev.openfeature.sdk.Client
import dev.openfeature.sdk.MutableContext
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service
import tools.jackson.core.JacksonException
import tools.jackson.databind.ObjectMapper
import java.time.Instant
import java.util.UUID

data class JourneyEvaluationInput(
    val clientId: String,
    val journeyType: String,
    val channel: String,
)

data class JourneyExecutionPlan(
    val variantName: String = DEFAULT_VARIANT,
    val mode: String = MODE_FULL,
    val enrichContactPoints: Boolean = true,
    val asyncAudit: Boolean = true,
) {
    companion object {
        const val DEFAULT_VARIANT = "default"
        const val MODE_FULL = "FULL"
        const val MODE_SIMPLIFIED = "SIMPLIFIED"
    }
}

data class JourneyDecisionOutput(
    val plan: JourneyExecutionPlan,
    val steps: List<String>,
)

/**
 * Domain event published via Spring Modulith Outbox for A/B analytics without any PII (ADR-019).
 */
data class JourneyTelemetryEvent(
    val personId: UUID,
    val clientId: String,
    val journeyType: String,
    val channel: String,
    val variantName: String,
    val executionMode: String,
    val durationMs: Long,
    val outcome: String,
    val occurredAt: Instant,
)

/**
 * Strategy pattern interface for dynamic journey orchestration (ADR-010, ADR-019).
 */
interface JourneyExecutionStrategy {
    fun supports(mode: String): Boolean

    fun describeSteps(plan: JourneyExecutionPlan): List<String>
}

@Component
class FullJourneyExecutionStrategy : JourneyExecutionStrategy {
    override fun supports(mode: String): Boolean = mode.equals(JourneyExecutionPlan.MODE_FULL, ignoreCase = true)

    override fun describeSteps(plan: JourneyExecutionPlan): List<String> =
        buildList {
            add("VALIDATE_IDENTITY")
            if (plan.enrichContactPoints) {
                add("SYNC_CONTACT_POINTS")
            }
            add("RECORD_LGPD_CONSENT")
            if (plan.asyncAudit) {
                add("PUBLISH_OUTBOX_AUDIT")
            }
        }
}

@Component
class SimplifiedJourneyExecutionStrategy : JourneyExecutionStrategy {
    override fun supports(mode: String): Boolean = mode.equals(JourneyExecutionPlan.MODE_SIMPLIFIED, ignoreCase = true)

    override fun describeSteps(plan: JourneyExecutionPlan): List<String> =
        buildList {
            add("VALIDATE_IDENTITY")
            add("RECORD_LGPD_CONSENT")
            if (plan.asyncAudit) {
                add("PUBLISH_OUTBOX_AUDIT")
            }
        }
}

/**
 * Evaluates CNCF OpenFeature flags backed by Unleash in-memory rules and selects the matching strategy.
 */
@Service
class JourneyService(
    private val openFeatureClient: Client,
    private val strategies: List<JourneyExecutionStrategy>,
    private val objectMapper: ObjectMapper,
) {
    private val logger = LoggerFactory.getLogger(JourneyService::class.java)

    fun evaluateJourney(input: JourneyEvaluationInput): JourneyDecisionOutput {
        val context =
            MutableContext(input.clientId).apply {
                add("clientId", input.clientId)
                add("journeyType", input.journeyType)
                add("channel", input.channel)
            }
        val details = openFeatureClient.getStringDetails(FLAG_KEY, DEFAULT_PAYLOAD_JSON, context)
        val variantName = details.variant ?: JourneyExecutionPlan.DEFAULT_VARIANT
        val parsed = parsePlan(details.value, variantName)
        val strategy =
            strategies.firstOrNull { it.supports(parsed.mode) }
                ?: strategies.first()
        return JourneyDecisionOutput(plan = parsed, steps = strategy.describeSteps(parsed))
    }

    private fun parsePlan(
        rawJson: String,
        variantName: String,
    ): JourneyExecutionPlan =
        try {
            val payload = objectMapper.readValue(rawJson, JourneyFlagPayload::class.java)
            JourneyExecutionPlan(
                variantName = variantName,
                mode = payload.mode,
                enrichContactPoints = payload.enrichContactPoints,
                asyncAudit = payload.asyncAudit,
            )
        } catch (ex: JacksonException) {
            logger.warn("Invalid OpenFeature journey payload, falling back to default plan: {}", ex::class.simpleName)
            JourneyExecutionPlan(variantName = variantName)
        }

    private data class JourneyFlagPayload(
        val mode: String = JourneyExecutionPlan.MODE_FULL,
        val enrichContactPoints: Boolean = true,
        val asyncAudit: Boolean = true,
    )

    companion object {
        const val FLAG_KEY = "journey-execution-config"
        private const val DEFAULT_PAYLOAD_JSON =
            """{"mode":"FULL","enrichContactPoints":true,"asyncAudit":true}"""
    }
}
