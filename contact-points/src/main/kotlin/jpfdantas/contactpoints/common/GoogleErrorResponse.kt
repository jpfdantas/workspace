package jpfdantas.contactpoints.common

/**
 * Google JSON Style Guide wrapper for error responses.
 */
data class GoogleErrorResponse(
    val apiVersion: String = GoogleDataResponse.API_VERSION,
    val error: ErrorBody,
) {
    data class ErrorBody(
        val code: Int,
        val message: String,
        val status: String,
        val errors: List<FieldErrorDetail> = emptyList(),
    ) {
        data class FieldErrorDetail(
            val domain: String,
            val reason: String,
            val message: String,
        )
    }
}
