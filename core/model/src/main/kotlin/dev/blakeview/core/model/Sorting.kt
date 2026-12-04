package dev.blakeview.core.model

enum class SortField { DATE, NAME, SIZE, TYPE }

data class SortOrder(
    val field: SortField = SortField.DATE,
    val descending: Boolean = true,
) {
    companion object {
        val Default = SortOrder()
        val LargestFirst = SortOrder(SortField.SIZE, descending = true)
    }
}

enum class GroupBy { DAY, MONTH, YEAR, NONE }

/** Quick filters shown as chips on the main photo grid. */
enum class MediaFilter { ALL, PHOTOS, VIDEOS, CAMERA, SCREENSHOTS, DOWNLOADS, MESSAGING, GIFS }

/** Applies [filter] to an item; the same rules are mirrored in SQL by the database layer. */
fun MediaFilter.matches(item: MediaItem): Boolean = when (this) {
    MediaFilter.ALL -> true
    MediaFilter.PHOTOS -> item.type == MediaType.IMAGE
    MediaFilter.VIDEOS -> item.type == MediaType.VIDEO
    MediaFilter.CAMERA -> item.category == MediaCategory.CAMERA
    MediaFilter.SCREENSHOTS -> item.category == MediaCategory.SCREENSHOT ||
        item.category == MediaCategory.SCREEN_RECORDING
    MediaFilter.DOWNLOADS -> item.category == MediaCategory.DOWNLOAD
    MediaFilter.MESSAGING -> item.category == MediaCategory.MESSAGING
    MediaFilter.GIFS -> item.isGif
}
