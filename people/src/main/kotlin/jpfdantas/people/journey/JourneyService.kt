package jpfdantas.people.journey

import dev.openfeature.sdk.Client
import dev.openfeature.sdk.MutableContext
import jpfdantas.people.journey.internal.JourneyExecutionStrategy
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import tools.jackson.core.JacksonException
import tools.jackson.databind.ObjectMapper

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
        val variantName = details.variant ?: JourneyDecisionOutput.ExecutionPlan.DEFAULT_VARIANT
        val parsed = parsePlan(details.value, variantName)
        val strategy =
            strategies.firstOrNull { it.supports(parsed.mode) }
                ?: strategies.first()
        return JourneyDecisionOutput(plan = parsed, steps = strategy.describeSteps(parsed))
    }

    private fun parsePlan(
        rawJson: String,
        variantName: String,
    ): JourneyDecisionOutput.ExecutionPlan =
        try {
            val payload = objectMapper.readValue(rawJson, JourneyFlagPayload::class.java)
            JourneyDecisionOutput.ExecutionPlan(
                variantName = variantName,
                mode = payload.mode,
                enrichContactPoints = payload.enrichContactPoints,
                asyncAudit = payload.asyncAudit,
            )
        } catch (ex: JacksonException) {
            logger.warn("Invalid OpenFeature journey payload, falling back to default plan: {}", ex::class.simpleName)
            JourneyDecisionOutput.ExecutionPlan(variantName = variantName)
        }

    private data class JourneyFlagPayload(
        val mode: String = JourneyDecisionOutput.ExecutionPlan.MODE_FULL,
        val enrichContactPoints: Boolean = true,
        val asyncAudit: Boolean = true,
    )

    companion object {
        const val FLAG_KEY = "journey-execution-config"
        private const val DEFAULT_PAYLOAD_JSON =
            """{"mode":"FULL","enrichContactPoints":true,"asyncAudit":true}"""
    }
}
