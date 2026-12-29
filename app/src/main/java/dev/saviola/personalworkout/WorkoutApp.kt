package dev.saviola.personalworkout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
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
    var showProgressOnEntry by rememberSaveable { mutableStateOf(false) }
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
        androidx.compose.material3.Surface {
            WorkoutPlayer(training, onHome = {
                destination = Destination.Programs
                training.close()
            }, onStatistics = {
                showProgressOnEntry = true
                destination = Destination.History
                training.close()
            })
        }
        return
    }
    var askToSave by rememberSaveable(editor.draft?.id) { mutableStateOf(false) }
    fun navigate(target: Destination) {
        showProgressOnEntry = false
        if (target == Destination.Programs) {
            if (editor.hasUnsavedChanges) askToSave = true else editor.close()
        }
        editor.preview = null
        destination = target
    }
    val back = destination.backDestination()
    BackHandler(enabled = back != null) { back?.let(::navigate) }
    Scaffold(bottomBar = {
        NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
            DestinationItem(Destination.Programs, destination.takeIf { editor.draft == null }, ::navigate)
            DestinationItem(Destination.Exercises, destination, ::navigate)
            val createLabel = stringResource(R.string.create_program)
            val creating = destination == Destination.Programs && editor.draft != null
            val palette = MaterialTheme.colorScheme
            NavigationBarItem(selected = creating,
                colors = NavigationBarItemDefaults.colors(indicatorColor = androidx.compose.ui.graphics.Color.Transparent),
                modifier = Modifier.semantics { contentDescription = createLabel },
                onClick = {
                    if (editor.draft == null) editor.open(ProgramDraft())
                    destination = Destination.Programs
                }, icon = {
                    Box(Modifier.size(46.dp, 30.dp).background(
                        if (creating) palette.inverseSurface else palette.primaryContainer, RoundedCornerShape(11.dp)),
                        contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.nav_create), null,
                            Modifier.size(20.dp), tint = if (creating) palette.inverseOnSurface else palette.onPrimaryContainer)
                    }
                }, label = { NavLabel(R.string.create_short) })
            DestinationItem(Destination.History, destination, ::navigate)
            DestinationItem(Destination.Settings, destination, ::navigate)
        }
    }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).padding(WorkoutSpacing.screen)) {
            val sectionLabel = when (destination) {
                Destination.Programs -> R.string.program_studio
                Destination.Settings -> R.string.preferences_label
                else -> null
            }
            if (sectionLabel != null) {
                Text(stringResource(sectionLabel), color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            }
            val title = when {
                destination != Destination.Programs -> destination.label
                editor.draft == null -> R.string.my_programs
                else -> R.string.program_builder_title
            }
            Text(stringResource(title), style = MaterialTheme.typography.headlineMedium)
            if (destination == Destination.Settings) {
                AppearanceControls(theme, language, onTheme, onLanguage, cueControls, backupControls, updateControls)
            } else if (destination == Destination.Exercises) {
                ExerciseLibrary(loadExercises, saveExercise)
            } else if (destination == Destination.Programs) {
                Programs(programs, loadExercises, editor, askToSave, { askToSave = false }, training::start)
            } else {
                SessionHistory(sessionLog, session, progress, showProgressOnEntry)
            }
        }
    }
}

@Composable
private fun RowScope.DestinationItem(tab: Destination, selected: Destination?, navigate: (Destination) -> Unit) {
    val name = stringResource(tab.label)
    NavigationBarItem(
        modifier = Modifier.semantics { contentDescription = name },
        colors = NavigationBarItemDefaults.colors(selectedTextColor = MaterialTheme.colorScheme.onSurface),
        selected = selected == tab,
        onClick = { navigate(tab) },
        icon = { Icon(painterResource(tab.icon), null, Modifier.size(20.dp)) },
        label = { NavLabel(tab.label) },
    )
}

@Composable
private fun NavLabel(label: Int) {
    Text(stringResource(label), Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelMedium,
        fontSize = 10.sp, lineHeight = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}
