package jpfdantas.people.journey.internal

import jpfdantas.people.journey.JourneyDecisionOutput
import org.springframework.stereotype.Component

@Component
class SimplifiedJourneyExecutionStrategy : JourneyExecutionStrategy {
    override fun supports(mode: String): Boolean =
        mode.equals(JourneyDecisionOutput.ExecutionPlan.MODE_SIMPLIFIED, ignoreCase = true)

    override fun describeSteps(plan: JourneyDecisionOutput.ExecutionPlan): List<String> =
        buildList {
            add("VALIDATE_IDENTITY")
            add("RECORD_LGPD_CONSENT")
            if (plan.asyncAudit) {
                add("PUBLISH_OUTBOX_AUDIT")
            }
        }
}
