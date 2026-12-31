package dev.saviola.personalworkout

import android.os.Bundle
import android.os.Build
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.saviola.personalworkout.data.WorkoutBackups
import dev.saviola.personalworkout.programs.ProgramEditorState
import dev.saviola.personalworkout.settings.CueOption
import dev.saviola.personalworkout.settings.BackupControls
import dev.saviola.personalworkout.settings.BackupState
import dev.saviola.personalworkout.designsystem.WorkoutTheme
import dev.saviola.personalworkout.domain.Language
import dev.saviola.personalworkout.domain.ThemeMode
import dev.saviola.personalworkout.exercises.catalog
import dev.saviola.personalworkout.exercises.LocalArtworkOverrides
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.catch
import java.io.IOException

class MainActivity : AppCompatActivity() {
    private var platformLanguage by mutableStateOf(Language.System)

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT >= 33) {
            val tag = AppCompatDelegate.getApplicationLocales().toLanguageTags()
            platformLanguage = Language.entries.find { it.tag == tag } ?: Language.System
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settings = (application as WorkoutApplication).appearance
        val checks = (application as WorkoutApplication).updateChecks
        val programEditor = ViewModelProvider(this)[ProgramEditorState::class.java]
        val app = application as WorkoutApplication
        val backupState = ViewModelProvider(this, viewModelFactory {
            initializer {
                BackupState(WorkoutBackups(app, app.workouts, catalog.map { it.definition(app.resources) }), app.contentResolver)
            }
        })[BackupState::class.java]
        val training = (application as WorkoutApplication).training
        lifecycleScope.launch { checks.check(manual = false) }
        setContent {
            var failed by remember { mutableStateOf(false) }
            var attempt by remember { mutableStateOf(0) }
            val values = remember(attempt) {
                settings.appearance.catch { if (it is IOException) failed = true else throw it }
            }
            val stored by values.collectAsStateWithLifecycle(initialValue = null)
            val overrideFlow = remember {
                app.workouts.artworkOverrides.catch {
                    if (it !is android.database.sqlite.SQLiteException) throw it
                    android.util.Log.w("WorkoutArtwork", "Artwork overrides unavailable; displaying originals")
                    emit(emptyMap())
                }
            }
            val overrides by overrideFlow.collectAsStateWithLifecycle(initialValue = emptyMap())
            val appearance = stored
            if (failed || appearance == null) {
                WorkoutTheme {
                    Column(Modifier.safeDrawingPadding()) {
                        if (failed) {
                            Text(stringResource(R.string.settings_error))
                            Button(onClick = { failed = false; attempt++ }) { Text(stringResource(R.string.retry)) }
                        } else CircularProgressIndicator()
                    }
                }
                return@setContent
            }
            val platformLocales = Build.VERSION.SDK_INT >= 33
            val language = if (platformLocales) platformLanguage else appearance.language
            LaunchedEffect(language) {
                if (!platformLocales) applyLanguage(language)
            }
            val dark = when (appearance.theme) {
                ThemeMode.Dark -> true
                ThemeMode.Light -> false
                ThemeMode.System -> isSystemInDarkTheme()
            }
            WorkoutTheme(dark) {
                androidx.compose.runtime.SideEffect {
                    training.cues = appearance.cues
                    androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                }
                CompositionLocalProvider(LocalArtworkOverrides provides overrides) {
                    WorkoutApp(appearance.theme, language,
                    programs = (application as WorkoutApplication).workouts,
                    sessionLog = (application as WorkoutApplication).workouts::sessionLog,
                    progress = (application as WorkoutApplication).workouts::progress,
                    session = (application as WorkoutApplication).workouts::session,
                    editor = programEditor,
                    training = training,
                    cueControls = {
                        CueOption(R.string.workout_voice, appearance.cues.voice) { enabled ->
                            save({ settings.setVoice(enabled) }, { failed = true })
                        }
                        CueOption(R.string.workout_sound, appearance.cues.sound) { enabled ->
                            save({ settings.setSound(enabled) }, { failed = true })
                        }
                        CueOption(R.string.workout_vibration, appearance.cues.vibration) { enabled ->
                            save({ settings.setVibration(enabled) }, { failed = true })
                        }
                    },
                    updateControls = {
                        val state by checks.state.collectAsStateWithLifecycle()
                        dev.saviola.personalworkout.updates.UpdateControls(state,
                            activeWorkout = training.current?.finished == false,
                            onCheck = { lifecycleScope.launch { checks.check(manual = true) } },
                            configure = { auto, days -> lifecycleScope.launch { checks.configure(auto, days) } })
                    },
                    backupControls = { BackupControls(backupState) { programEditor.close() } },
                    loadExercises = {
                        app.loadCatalog(resources)
                    },
                    saveExercise = (application as WorkoutApplication).workouts::saveCustomExercise,
                    replaceArtwork = { id, expected, draft ->
                        app.workouts.replaceArtwork(id, expected, draft, dev.saviola.personalworkout.data.ExerciseImages(app))
                    },
                    resetArtwork = { id, key ->
                        app.workouts.resetArtwork(id, key, dev.saviola.personalworkout.data.ExerciseImages(app))
                    },
                    onTheme = { save({ settings.setTheme(it) }, { failed = true }) },
                    onLanguage = {
                        if (platformLocales) {
                            applyLanguage(it)
                            platformLanguage = it
                        }
                        else save({ settings.setLanguage(it) }, { failed = true })
                    },
                    )
                }
            }
        }
    }

    private fun save(write: suspend () -> Unit, onError: () -> Unit) {
        lifecycleScope.launch {
            try {
                write()
            } catch (_: IOException) {
                onError()
            }
        }
    }

    private fun applyLanguage(language: Language) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.tag))
    }
}
