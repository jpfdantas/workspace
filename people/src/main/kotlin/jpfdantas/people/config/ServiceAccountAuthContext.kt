package jpfdantas.people.config

/**
 * Thread-scoped marker enabling service-account (`client_credentials`) authentication exclusively
 * inside background reconciliation workers that have no active user JWT.
 */
object ServiceAccountAuthContext {
    private val active = ThreadLocal.withInitial { false }

    fun isActive(): Boolean = active.get()

    fun <T> runAsServiceAccount(block: () -> T): T {
        val previous = active.get()
        active.set(true)
        return try {
            block()
        } finally {
            if (previous) {
                active.set(true)
            } else {
                active.remove()
            }
        }
    }
}
