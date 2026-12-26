package dev.saviola.personalworkout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import dev.saviola.personalworkout.programs.ProgramDraft
import dev.saviola.personalworkout.settings.AppearanceControls
import dev.saviola.personalworkout.exercises.ExerciseLibrary
import dev.saviola.personalworkout.domain.ExerciseDefinition
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import dev.saviola.personalworkout.domain.Language
import dev.saviola.personalworkout.domain.ThemeMode
import dev.saviola.personalworkout.domain.ProgramRepository
import dev.saviola.personalworkout.domain.SessionDetails
import dev.saviola.personalworkout.domain.SessionRecord
import dev.saviola.personalworkout.domain.WorkoutProgress
import dev.saviola.personalworkout.history.SessionHistory
import dev.saviola.personalworkout.programs.ProgramEditorState
import dev.saviola.personalworkout.programs.Programs
import dev.saviola.personalworkout.training.TrainingState
import dev.saviola.personalworkout.training.WorkoutPlayer

internal enum class Destination(val label: Int, val icon: Int) {
    Programs(R.string.programs, R.drawable.nav_home),
    Exercises(R.string.exercises, R.drawable.nav_exercises),
    History(R.string.history, R.drawable.nav_history),
    Settings(R.string.settings, R.drawable.nav_settings);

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
    session: suspend (String) -> SessionRecord?,
    progress: suspend () -> WorkoutProgress,
    editor: ProgramEditorState,
    training: TrainingState,
    cueControls: @Composable () -> Unit,
    updateControls: @Composable () -> Unit,
    backupControls: @Composable () -> Unit,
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
    var confirmDiscard by rememberSaveable(editor.draft?.id) { mutableStateOf(false) }
    fun openPrograms() {
        editor.close()
        destination = Destination.Programs
    }
    fun navigate(target: Destination) {
        if (target != Destination.Programs) destination = target
        else if (editor.hasUnsavedChanges) confirmDiscard = true
        else openPrograms()
    }
    val back = destination.backDestination()
    BackHandler(enabled = back != null) { back?.let(::navigate) }
    if (confirmDiscard && editor.hasUnsavedChanges) {
        AlertDialog(onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.discard_program_changes)) },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; openPrograms() }) { Text(stringResource(R.string.discard_changes)) } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.cancel_edit)) } })
    }
    Scaffold(bottomBar = {
        NavigationBar {
            DestinationItem(Destination.Programs, destination.takeIf { editor.draft == null }, ::navigate)
            DestinationItem(Destination.Exercises, destination, ::navigate)
            Box(Modifier.weight(1f).align(Alignment.CenterVertically), contentAlignment = Alignment.Center) {
                FilledIconButton(onClick = {
                    if (editor.draft == null) editor.open(ProgramDraft())
                    destination = Destination.Programs
                }) {
                    Icon(painterResource(R.drawable.nav_create), stringResource(R.string.create_program))
                }
            }
            DestinationItem(Destination.History, destination, ::navigate)
            DestinationItem(Destination.Settings, destination, ::navigate)
        }
    }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).padding(WorkoutSpacing.screen)) {
            Text(stringResource(destination.label), style = MaterialTheme.typography.headlineMedium)
            if (destination == Destination.Settings) {
                AppearanceControls(theme, language, onTheme, onLanguage) {
                    cueControls()
                    updateControls()
                    backupControls()
                }
            } else if (destination == Destination.Exercises) {
                ExerciseLibrary(loadExercises, saveExercise)
            } else if (destination == Destination.Programs) {
                Programs(programs, loadExercises, editor, training::start)
            } else {
                SessionHistory(sessionLog, session, progress)
            }
        }
    }
}

@Composable
private fun RowScope.DestinationItem(tab: Destination, selected: Destination?, navigate: (Destination) -> Unit) {
    NavigationBarItem(
        selected = selected == tab,
        onClick = { navigate(tab) },
        icon = { Icon(painterResource(tab.icon), stringResource(tab.label)) },
    )
}
