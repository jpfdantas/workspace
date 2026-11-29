package jpfdantas.people.config

data class TokenExchangeInput(
    val registrationId: String,
    val subjectToken: String,
    val subject: String,
    val scopes: Set<String>,
)
