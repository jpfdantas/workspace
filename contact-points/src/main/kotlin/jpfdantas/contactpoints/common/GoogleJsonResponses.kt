package jpfdantas.contactpoints.common

import org.springframework.data.domain.Page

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

/**
 * Google JSON Style Guide wrapper for paginated payloads.
 */
data class GooglePageResponse<T>(
    val apiVersion: String = GoogleDataResponse.API_VERSION,
    val data: PageData<T>,
) {
    companion object {
        fun <T : Any> from(page: Page<T>): GooglePageResponse<T> =
            GooglePageResponse(
                data =
                    PageData(
                        items = page.content,
                        pageIndex = page.number,
                        pageSize = page.size,
                        totalItems = page.totalElements,
                        totalPages = page.totalPages,
                        hasNext = page.hasNext(),
                        hasPrevious = page.hasPrevious(),
                    ),
            )
    }
}

data class PageData<T>(
    val items: List<T>,
    val pageIndex: Int,
    val pageSize: Int,
    val totalItems: Long,
    val totalPages: Int,
    val hasNext: Boolean,
    val hasPrevious: Boolean,
)

/**
 * Google JSON Style Guide wrapper for error responses.
 */
data class GoogleErrorResponse(
    val apiVersion: String = GoogleDataResponse.API_VERSION,
    val error: ErrorBody,
)

data class ErrorBody(
    val code: Int,
    val message: String,
    val status: String,
    val errors: List<FieldErrorDetail> = emptyList(),
)

data class FieldErrorDetail(
    val domain: String,
    val reason: String,
    val message: String,
)
