package dev.blakeview.core.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.blakeview.core.model.GroupBy
import dev.blakeview.core.model.SortField
import dev.blakeview.core.model.SortOrder
import dev.blakeview.core.model.ThemeMode
import dev.blakeview.core.model.TrashPolicy
import dev.blakeview.core.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
    suspend fun setTrashEnabled(enabled: Boolean) = update { it[Keys.TRASH_ENABLED] = enabled }
    suspend fun setTrashAutoDeleteDays(days: Int) = update { it[Keys.TRASH_DAYS] = TrashPolicy.clampDays(days) }
    suspend fun setOnboardingCompleted() = update { it[Keys.ONBOARDING] = true }

    suspend fun lastMediaStoreVersion(): String? = store.data.first()[Keys.MEDIASTORE_VERSION]
    suspend fun setLastMediaStoreVersion(version: String) = update { it[Keys.MEDIASTORE_VERSION] = version }

    private suspend fun update(block: (MutablePreferences) -> Unit) {
        store.edit { block(it) }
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
            trashEnabled = this[Keys.TRASH_ENABLED] ?: defaults.trashEnabled,
            trashAutoDeleteDays = this[Keys.TRASH_DAYS] ?: defaults.trashAutoDeleteDays,
            onboardingCompleted = this[Keys.ONBOARDING] ?: false,
        )
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val PURE_BLACK = booleanPreferencesKey("pure_black")
        val COLUMNS = intPreferencesKey("grid_columns")
        val GROUP_BY = stringPreferencesKey("group_by")
        val SORT_FIELD = stringPreferencesKey("sort_field")
        val SORT_DESC = booleanPreferencesKey("sort_desc")
        val TRASH_ENABLED = booleanPreferencesKey("trash_enabled")
        val TRASH_DAYS = intPreferencesKey("trash_auto_delete_days")
        val ONBOARDING = booleanPreferencesKey("onboarding_completed")
        val MEDIASTORE_VERSION = stringPreferencesKey("mediastore_version")
    }
}
