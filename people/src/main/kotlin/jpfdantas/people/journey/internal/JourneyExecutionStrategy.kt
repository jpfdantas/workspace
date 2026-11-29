package jpfdantas.people.journey.internal

import jpfdantas.people.journey.JourneyDecisionOutput

/**
 * Strategy pattern interface for dynamic journey orchestration (ADR-010, ADR-019).
 */
interface JourneyExecutionStrategy {
    fun supports(mode: String): Boolean

    fun describeSteps(plan: JourneyDecisionOutput.ExecutionPlan): List<String>
}
