package jpfdantas.people.config.internal

data class CachedExchangedToken(
    val accessToken: String,
    val expiresAtEpochSecond: Long,
    val scopes: Set<String>,
)
