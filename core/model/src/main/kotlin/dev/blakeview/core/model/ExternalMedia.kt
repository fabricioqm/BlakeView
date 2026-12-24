package dev.blakeview.core.model

/**
 * A photo or video that another app asked BlakeView to show ("Open with", camera preview,
 * WhatsApp, Downloads, file managers…).
 */
sealed interface ExternalMedia {
    /** The file is part of the indexed library: it opens in the full viewer, inside its folder. */
    data class InLibrary(val item: MediaItem) : ExternalMedia

    /** Any other file: it is shown on its own, without file actions. */
    data class Standalone(
        val uri: String,
        val mimeType: String,
        val displayName: String?,
        val size: Long?,
    ) : ExternalMedia {
        val isVideo: Boolean get() = mimeType.startsWith("video/", ignoreCase = true)
    }

    /** Not a photo or video, or it could not be read. */
    data object Unsupported : ExternalMedia
}
