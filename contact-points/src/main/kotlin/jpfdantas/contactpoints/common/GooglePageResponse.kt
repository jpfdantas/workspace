package jpfdantas.contactpoints.common

import org.springframework.data.domain.Page

/**
 * Google JSON Style Guide wrapper for paginated payloads.
 */
data class GooglePageResponse<T>(
    val apiVersion: String = GoogleDataResponse.API_VERSION,
    val data: PageData<T>,
) {
    data class PageData<T>(
        val items: List<T>,
        val pageIndex: Int,
        val pageSize: Int,
        val totalItems: Long,
        val totalPages: Int,
        val hasNext: Boolean,
        val hasPrevious: Boolean,
    )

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
