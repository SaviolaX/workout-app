package dev.saviola.personalworkout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.saviola.personalworkout.settings.AppearanceControls
import dev.saviola.personalworkout.exercises.ExerciseLibrary
import dev.saviola.personalworkout.domain.ExerciseDefinition
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import dev.saviola.personalworkout.domain.Language
import dev.saviola.personalworkout.domain.ThemeMode
import dev.saviola.personalworkout.domain.ProgramRepository
import dev.saviola.personalworkout.domain.SessionDetails
import dev.saviola.personalworkout.domain.SessionStatus
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import dev.saviola.personalworkout.programs.ProgramEditorState
import dev.saviola.personalworkout.programs.Programs
import dev.saviola.personalworkout.training.TrainingState
import dev.saviola.personalworkout.training.WorkoutPlayer

internal enum class Destination(val label: Int) {
    Programs(R.string.programs),
    Exercises(R.string.exercises),
    History(R.string.history),
    Settings(R.string.settings);

    fun backDestination(): Destination? = if (this == Programs) null else Programs
}

@Composable
internal fun WorkoutApp(
    theme: ThemeMode,
    language: Language,
    onTheme: (ThemeMode) -> Unit,
    onLanguage: (Language) -> Unit,
    loadExercises: suspend () -> List<ExerciseDefinition>,
    saveExercise: suspend (ExerciseDefinition?, ExerciseDefinition) -> Unit,
    programs: ProgramRepository,
    sessionLog: suspend () -> List<SessionDetails>,
    editor: ProgramEditorState,
    training: TrainingState,
    cueControls: @Composable () -> Unit,
    updateControls: @Composable () -> Unit,
) {
    var destination by rememberSaveable { mutableStateOf(Destination.Programs) }
    if (!training.ready) {
        Column(Modifier.padding(WorkoutSpacing.screen)) {
            if (training.storageError) {
                Text(stringResource(R.string.session_storage_error))
                androidx.compose.material3.Button(onClick = training::restore) { Text(stringResource(R.string.retry)) }
            } else androidx.compose.material3.CircularProgressIndicator()
        }
        return
    }
    if (training.engine != null) {
        androidx.compose.material3.Surface { WorkoutPlayer(training) }
        return
    }
    val back = destination.backDestination()
    BackHandler(enabled = back != null) { back?.let { destination = it } }
    Scaffold { insets ->
        Column(Modifier.fillMaxSize().padding(insets)) {
            ScrollableTabRow(selectedTabIndex = destination.ordinal, edgePadding = 0.dp) {
                Destination.entries.forEach { tab ->
                    Tab(
                        selected = destination == tab,
                        onClick = { destination = tab },
                        text = { Text(stringResource(tab.label)) },
                    )
                }
            }
            Column(Modifier.padding(WorkoutSpacing.screen)) {
                Text(stringResource(destination.label), style = MaterialTheme.typography.headlineMedium)
                if (destination == Destination.Settings) {
                    AppearanceControls(theme, language, onTheme, onLanguage) {
                        cueControls()
                        updateControls()
                    }
                } else if (destination == Destination.Exercises) {
                    ExerciseLibrary(loadExercises, saveExercise)
                } else if (destination == Destination.Programs) {
                    Programs(programs, loadExercises, editor, training::start)
                } else {
                    SessionLog(sessionLog)
                }
            }
        }
    }
}

@Composable
private fun SessionLog(load: suspend () -> List<SessionDetails>) {
    var sessions by remember { mutableStateOf<List<SessionDetails>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(attempt) {
        failed = false
        try { sessions = load() } catch (_: android.database.sqlite.SQLiteException) { failed = true }
    }
    val rows = sessions
    when {
        failed -> {
            Text(stringResource(R.string.session_storage_error))
            androidx.compose.material3.Button(onClick = { attempt++ }) { Text(stringResource(R.string.retry)) }
        }
        rows == null -> androidx.compose.material3.CircularProgressIndicator()
        rows.isEmpty() -> Text(stringResource(R.string.no_history))
        else -> {
            val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
            val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
            LazyColumn { items(rows, key = { it.id }) { row ->
                Text(row.programName, style = MaterialTheme.typography.titleMedium)
                Text(format.format(LocalDate.parse(row.localDate)))
                Text(stringResource(when (row.status) {
                    SessionStatus.Completed -> R.string.player_complete
                    SessionStatus.Cancelled -> R.string.player_cancelled
                    SessionStatus.Interrupted -> R.string.player_interrupted
                }))
            } }
        }
    }
}
