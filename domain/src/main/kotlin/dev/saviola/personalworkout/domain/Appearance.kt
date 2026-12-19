package dev.saviola.personalworkout.domain

import kotlinx.coroutines.flow.Flow

enum class ThemeMode { System, Light, Dark }
enum class Language(val tag: String) { System(""), English("en"), Ukrainian("uk") }
data class Appearance(val theme: ThemeMode, val language: Language)

interface AppearanceRepository {
    val appearance: Flow<Appearance>
    suspend fun setTheme(mode: ThemeMode)
    suspend fun setLanguage(language: Language)
}
