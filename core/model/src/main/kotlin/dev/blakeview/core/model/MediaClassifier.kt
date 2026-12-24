package dev.blakeview.core.model

/** Deduces the [MediaCategory] of a file from its folder and name. */
object MediaClassifier {
    private val messagingApps = listOf("whatsapp", "telegram", "signal", "messenger", "instagram", "viber", "wechat")
    private val screenRecordingHints = listOf("screenrecord", "screen recordings", "screen_recordings", "screenrecorder")
    private val screenshotHints = listOf("screenshots", "screenshot", "capturas")

    fun categorize(relativePath: String, displayName: String): MediaCategory {
        val path = relativePath.lowercase()
        val name = displayName.lowercase()
        return when {
            screenRecordingHints.any { it in path } -> MediaCategory.SCREEN_RECORDING
            screenshotHints.any { it in path } || name.startsWith("screenshot") -> MediaCategory.SCREENSHOT
            messagingApps.any { it in path } -> MediaCategory.MESSAGING
            path.startsWith("download") -> MediaCategory.DOWNLOAD
            path.startsWith("dcim/") -> MediaCategory.CAMERA
            else -> MediaCategory.OTHER
        }
    }
}
