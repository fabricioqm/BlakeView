package dev.blakeview.core.model

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class UserSettings(
    /** The design is dark-first. */
    val themeMode: ThemeMode = ThemeMode.DARK,
    /** Off by default: wallpaper colors make the app look like any stock Google app. */
    val dynamicColor: Boolean = false,
    val pureBlack: Boolean = false,
    val gridColumns: Int = DEFAULT_COLUMNS,
    val groupBy: GroupBy = GroupBy.DAY,
    val sort: SortOrder = SortOrder.Default,
    val onboardingCompleted: Boolean = false,
) {
    companion object {
        const val MIN_COLUMNS = 2
        const val MAX_COLUMNS = 7
        const val DEFAULT_COLUMNS = 4
    }
}
