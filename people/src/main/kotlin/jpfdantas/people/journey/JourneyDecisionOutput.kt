package jpfdantas.people.journey

data class JourneyDecisionOutput(
    val plan: ExecutionPlan,
    val steps: List<String>,
) {
    data class ExecutionPlan(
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
}
