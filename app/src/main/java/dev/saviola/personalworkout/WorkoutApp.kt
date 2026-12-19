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

internal enum class Destination(val label: Int, val message: Int? = null) {
    Programs(R.string.programs, R.string.no_programs),
    Exercises(R.string.exercises),
    History(R.string.history, R.string.no_history),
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
    updateControls: @Composable () -> Unit,
) {
    var destination by rememberSaveable { mutableStateOf(Destination.Programs) }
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
                    AppearanceControls(theme, language, onTheme, onLanguage, updateControls)
                } else if (destination == Destination.Exercises) {
                    ExerciseLibrary(loadExercises)
                } else {
                    destination.message?.let { Text(stringResource(it)) }
                }
            }
        }
    }
}
