package dev.blakeview.core.model

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class UserSettings(
    /** "Cuarto oscuro" is designed dark-first. */
    val themeMode: ThemeMode = ThemeMode.DARK,
    /** Off by default: wallpaper colors make the app look like any stock Google app. */
    val dynamicColor: Boolean = false,
    val pureBlack: Boolean = false,
    val gridColumns: Int = DEFAULT_COLUMNS,
    val groupBy: GroupBy = GroupBy.DAY,
    val sort: SortOrder = SortOrder.Default,
    /** When false, deleting removes files permanently (after a double confirmation). */
    val trashEnabled: Boolean = true,
    /** 0 = the app never purges; 1..30 = purge items older than N days. */
    val trashAutoDeleteDays: Int = TrashPolicy.SYSTEM_RETENTION_DAYS,
    val onboardingCompleted: Boolean = false,
) {
    companion object {
        const val MIN_COLUMNS = 2
        const val MAX_COLUMNS = 7
        const val DEFAULT_COLUMNS = 4
    }
}
