package dev.saviola.personalworkout.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

private val Context.appearanceStore by preferencesDataStore("appearance")
internal enum class ThemeMode { System, Light, Dark }
internal enum class Language(val tag: String) { System(""), English("en"), Ukrainian("uk") }
internal data class Appearance(val theme: ThemeMode, val language: Language)

internal class AppearanceSettings(context: Context) {
    private val store = context.applicationContext.appearanceStore
    private val themeKey = stringPreferencesKey("theme")
    private val languageKey = stringPreferencesKey("language")
    val appearance = store.data.map { prefs ->
        Appearance(
            ThemeMode.entries.find { it.name == prefs[themeKey] } ?: ThemeMode.System,
            Language.entries.find { it.tag == prefs[languageKey] } ?: Language.System,
        )
    }

    suspend fun setTheme(mode: ThemeMode) { store.edit { it[themeKey] = mode.name } }
    suspend fun setLanguage(language: Language) { store.edit { it[languageKey] = language.tag } }
}
