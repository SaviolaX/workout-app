package dev.saviola.personalworkout.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map
import dev.saviola.personalworkout.domain.*

private val Context.appearanceStore by preferencesDataStore("appearance")

class AppearanceSettings(context: Context) : AppearanceRepository {
    private val store = context.applicationContext.appearanceStore
    private val themeKey = stringPreferencesKey("theme")
    private val languageKey = stringPreferencesKey("language")
    private val soundKey = booleanPreferencesKey("sound")
    private val vibrationKey = booleanPreferencesKey("vibration")
    private val voiceKey = booleanPreferencesKey("voice")
    override val appearance = store.data.map { prefs ->
        Appearance(
            ThemeMode.entries.find { it.name == prefs[themeKey] } ?: ThemeMode.System,
            Language.entries.find { it.tag == prefs[languageKey] } ?: Language.System,
            CuePreferences(prefs[soundKey] ?: true, prefs[vibrationKey] ?: true, prefs[voiceKey] ?: true),
        )
    }

    override suspend fun setTheme(mode: ThemeMode) { store.edit { it[themeKey] = mode.name } }
    override suspend fun setLanguage(language: Language) { store.edit { it[languageKey] = language.tag } }
    override suspend fun setSound(enabled: Boolean) { store.edit { it[soundKey] = enabled } }
    override suspend fun setVibration(enabled: Boolean) { store.edit { it[vibrationKey] = enabled } }
    override suspend fun setVoice(enabled: Boolean) { store.edit { it[voiceKey] = enabled } }
}
