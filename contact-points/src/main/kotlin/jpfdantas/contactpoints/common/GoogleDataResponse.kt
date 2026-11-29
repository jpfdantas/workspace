package jpfdantas.contactpoints.common

/**
 * Google JSON Style Guide wrapper for single-item payloads.
 */
data class GoogleDataResponse<T>(
    val apiVersion: String = API_VERSION,
    val data: T,
) {
    companion object {
        const val API_VERSION = "1.0"
    }
}
