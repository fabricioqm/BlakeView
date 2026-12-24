package dev.blakeview.core.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.blakeview.core.model.BackgroundMode
import dev.blakeview.core.model.BackgroundUnit
import dev.blakeview.core.model.GalleryBackground
import dev.blakeview.core.model.GalleryPicture
import dev.blakeview.core.model.GroupBy
import dev.blakeview.core.model.SortField
import dev.blakeview.core.model.SortOrder
import dev.blakeview.core.model.ThemeMode
import dev.blakeview.core.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** User preferences, stored only on the device. */
@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val store get() = context.settingsStore

    val settings: Flow<UserSettings> = store.data.map { it.toSettings() }.distinctUntilChanged()

    /** Apart from [settings]: it can change every few seconds and must not make the photos load again. */
    val background: Flow<GalleryBackground> = store.data.map { it.toBackground() }.distinctUntilChanged()

    suspend fun current(): UserSettings = settings.first()

    suspend fun setThemeMode(mode: ThemeMode) = update { it[Keys.THEME] = mode.name }
    suspend fun setDynamicColor(enabled: Boolean) = update { it[Keys.DYNAMIC_COLOR] = enabled }
    suspend fun setPureBlack(enabled: Boolean) = update { it[Keys.PURE_BLACK] = enabled }
    suspend fun setGridColumns(columns: Int) = update {
        it[Keys.COLUMNS] = columns.coerceIn(UserSettings.MIN_COLUMNS, UserSettings.MAX_COLUMNS)
    }
    suspend fun setGroupBy(groupBy: GroupBy) = update { it[Keys.GROUP_BY] = groupBy.name }
    suspend fun setSort(sort: SortOrder) = update {
        it[Keys.SORT_FIELD] = sort.field.name
        it[Keys.SORT_DESC] = sort.descending
    }
    suspend fun setBackgroundMode(mode: BackgroundMode) = updateBackground { it.copy(mode = mode) }
    suspend fun setFixedBackground(picture: GalleryPicture) = updateBackground { it.copy(fixed = picture) }
    suspend fun toggleRandomBackground(picture: GalleryPicture) = updateBackground { it.toggled(picture) }
    suspend fun setBackgroundOnOpen(onOpen: Boolean) = updateBackground { it.copy(onOpen = onOpen) }
    suspend fun setBackgroundInterval(every: Int, unit: BackgroundUnit) = updateBackground {
        it.copy(every = every.coerceIn(GalleryBackground.EVERY), unit = unit)
    }

    /** Changes the random background if it is time for it (see [GalleryBackground.refreshed]). */
    suspend fun refreshBackground(leaving: Boolean = false) {
        try {
            updateBackground(leaving) { it }
        } catch (_: IOException) {
            // Storage full: the picture stays as it is, which is no reason to stop the app.
        }
    }

    private suspend fun updateBackground(leaving: Boolean = false, change: (GalleryBackground) -> GalleryBackground) = update {
        val old = it.toBackground()
        val new = change(old).refreshed(System.currentTimeMillis(), leaving)
        if (new == old) return@update
        it[Keys.BACKGROUND_MODE] = new.mode.name
        it[Keys.BACKGROUND_FIXED] = new.fixed.name
        it[Keys.BACKGROUND_POOL] = new.pool.mapTo(mutableSetOf()) { picture -> picture.name }
        it[Keys.BACKGROUND_ON_OPEN] = new.onOpen
        it[Keys.BACKGROUND_EVERY] = new.every
        it[Keys.BACKGROUND_UNIT] = new.unit.name
        new.shown?.let { shown -> it[Keys.BACKGROUND_SHOWN] = shown.name }
        it[Keys.BACKGROUND_SINCE] = new.shownSince
    }

    suspend fun setOnboardingCompleted() = update { it[Keys.ONBOARDING] = true }

    suspend fun lastMediaStoreVersion(): String? = store.data.first()[Keys.MEDIASTORE_VERSION]
    suspend fun setLastMediaStoreVersion(version: String) = update { it[Keys.MEDIASTORE_VERSION] = version }

    private suspend fun update(block: (MutablePreferences) -> Unit) {
        store.edit { block(it) }
    }

    private fun Preferences.toBackground(): GalleryBackground {
        val defaults = GalleryBackground()
        val pictures = GalleryPicture.entries.associateBy { it.name }
        return GalleryBackground(
            mode = enumOr(this[Keys.BACKGROUND_MODE], defaults.mode),
            fixed = enumOr(this[Keys.BACKGROUND_FIXED], defaults.fixed),
            pool = this[Keys.BACKGROUND_POOL]?.mapNotNullTo(mutableSetOf()) { pictures[it] }?.ifEmpty { null } ?: defaults.pool,
            onOpen = this[Keys.BACKGROUND_ON_OPEN] ?: defaults.onOpen,
            every = this[Keys.BACKGROUND_EVERY]?.coerceIn(GalleryBackground.EVERY) ?: defaults.every,
            unit = enumOr(this[Keys.BACKGROUND_UNIT], defaults.unit),
            shown = this[Keys.BACKGROUND_SHOWN]?.let { pictures[it] },
            shownSince = this[Keys.BACKGROUND_SINCE] ?: 0,
        )
    }

    private fun Preferences.toSettings(): UserSettings {
        val defaults = UserSettings()
        return UserSettings(
            themeMode = enumOr(this[Keys.THEME], defaults.themeMode),
            dynamicColor = this[Keys.DYNAMIC_COLOR] ?: defaults.dynamicColor,
            pureBlack = this[Keys.PURE_BLACK] ?: defaults.pureBlack,
            gridColumns = this[Keys.COLUMNS] ?: defaults.gridColumns,
            groupBy = enumOr(this[Keys.GROUP_BY], defaults.groupBy),
            sort = SortOrder(
                field = enumOr(this[Keys.SORT_FIELD], SortField.DATE),
                descending = this[Keys.SORT_DESC] ?: true,
            ),
            onboardingCompleted = this[Keys.ONBOARDING] ?: false,
        )
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val PURE_BLACK = booleanPreferencesKey("pure_black")
        // Not "background_mode": version 0.7.0 wrote a random picture there without being asked to.
        val BACKGROUND_MODE = stringPreferencesKey("background_type")
        val BACKGROUND_FIXED = stringPreferencesKey("background_fixed")
        val BACKGROUND_POOL = stringSetPreferencesKey("background_pool")
        val BACKGROUND_ON_OPEN = booleanPreferencesKey("background_on_open")
        val BACKGROUND_EVERY = intPreferencesKey("background_every")
        val BACKGROUND_UNIT = stringPreferencesKey("background_unit")
        val BACKGROUND_SHOWN = stringPreferencesKey("background_shown")
        val BACKGROUND_SINCE = longPreferencesKey("background_since")
        val COLUMNS = intPreferencesKey("grid_columns")
        val GROUP_BY = stringPreferencesKey("group_by")
        val SORT_FIELD = stringPreferencesKey("sort_field")
        val SORT_DESC = booleanPreferencesKey("sort_desc")
        val ONBOARDING = booleanPreferencesKey("onboarding_completed")
        val MEDIASTORE_VERSION = stringPreferencesKey("mediastore_version")
    }
}
