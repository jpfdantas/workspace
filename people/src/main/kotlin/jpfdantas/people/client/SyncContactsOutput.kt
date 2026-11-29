package jpfdantas.people.client

data class SyncContactsOutput(
    val synced: Boolean,
    val fallbackTriggered: Boolean,
)
