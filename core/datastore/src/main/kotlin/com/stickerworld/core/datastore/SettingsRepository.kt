package com.stickerworld.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
)

interface SettingsRepository {
    val settings: Flow<UserSettings>

    suspend fun setThemeMode(mode: ThemeMode)
}

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "user_settings",
)

@Singleton
class PreferencesSettingsRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : SettingsRepository {
        override val settings: Flow<UserSettings> =
            context.settingsDataStore.data
                .catch { error ->
                    if (error is IOException) emit(emptyPreferences()) else throw error
                }
                .map { preferences ->
                    val storedMode = preferences[ThemeModeKey]
                    val themeMode =
                        storedMode
                            ?.let { name -> runCatching { ThemeMode.valueOf(name) }.getOrNull() }
                            ?: ThemeMode.DARK
                    UserSettings(themeMode = themeMode)
                }

        override suspend fun setThemeMode(mode: ThemeMode) {
            context.settingsDataStore.edit { preferences ->
                preferences[ThemeModeKey] = mode.name
            }
        }

        private companion object {
            val ThemeModeKey = stringPreferencesKey("theme_mode")
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class SettingsModule {
    @Binds
    @Singleton
    abstract fun bindSettingsRepository(repository: PreferencesSettingsRepository): SettingsRepository
}
