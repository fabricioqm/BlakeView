package dev.blakeview.core.model

/** Deduces the [MediaCategory] of a file from its folder and name. */
object MediaClassifier {
    private val messagingApps = listOf("whatsapp", "telegram", "signal", "messenger", "instagram", "viber", "wechat")
    private val screenRecordingHints = listOf("screenrecord", "screen recordings", "screen_recordings", "screenrecorder")
    private val screenshotHints = listOf("screenshots", "screenshot", "capturas")

    /** What the folders or the package of each app contain. More specific ones first. */
    private val originApps = listOf(
        "whatsapp business" to "WhatsApp Business",
        "com.facebook.orca" to "Messenger",
        "com.whatsapp.w4b" to "WhatsApp Business",
        "whatsapp" to "WhatsApp",
        "telegram" to "Telegram",
        "signal" to "Signal",
        "messenger" to "Messenger",
        "instagram" to "Instagram",
        "facebook" to "Facebook",
        "viber" to "Viber",
        "wechat" to "WeChat",
        "snapchat" to "Snapchat",
        "tiktok" to "TikTok",
        "twitter" to "Twitter",
        "pinterest" to "Pinterest",
        "blakeview" to "BlakeView",
    )

    /** "IMG-20251224-WA0007.jpg": WhatsApp's own names, kept when the file is moved elsewhere. */
    private val whatsAppName = Regex("(IMG|VID|STK)-\\d{8}-WA\\d+.*", RegexOption.IGNORE_CASE)

    /** App that saved the file, as far as its folder or its name tell. */
    fun originApp(relativePath: String, displayName: String): String? {
        val path = relativePath.lowercase()
        return originApps.firstOrNull { (hint, _) -> hint in path }?.second
            ?: "WhatsApp".takeIf { whatsAppName.matches(displayName) }
    }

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
