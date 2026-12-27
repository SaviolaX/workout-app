package dev.saviola.personalworkout.domain

import kotlinx.coroutines.flow.Flow

enum class ThemeMode { System, Light, Dark }
enum class Language(val tag: String) { System(""), English("en"), Ukrainian("uk") }
data class CuePreferences(val sound: Boolean = true, val vibration: Boolean = true, val voice: Boolean = true)
data class Appearance(val theme: ThemeMode, val language: Language, val cues: CuePreferences = CuePreferences())

interface AppearanceRepository {
    val appearance: Flow<Appearance>
    suspend fun setTheme(mode: ThemeMode)
    suspend fun setLanguage(language: Language)
    suspend fun setSound(enabled: Boolean)
    suspend fun setVibration(enabled: Boolean)
    suspend fun setVoice(enabled: Boolean)
}
