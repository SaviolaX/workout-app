package dev.saviola.personalworkout.programs

import android.database.sqlite.SQLiteException
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.designsystem.WorkoutFormCard
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import dev.saviola.personalworkout.domain.*
import dev.saviola.personalworkout.history.WeeklyActivity
import kotlinx.coroutines.launch
import java.time.LocalDate

internal fun homePrograms(saved: List<WorkoutProgram>, history: List<SessionDetails>): List<WorkoutProgram> {
    val available = saved.filter { it.entries.isNotEmpty() }.associateBy { it.details.id }
    val recent = history.asSequence().sortedByDescending { it.startedAtMillis }
        .map { it.programId }.distinct().mapNotNull(available::get).take(4).toList()
    return recent.ifEmpty { available.values.take(1) }
}

@Composable
internal fun WorkoutHome(programs: ProgramRepository, loadExercises: suspend () -> List<ExerciseDefinition>,
    sessionLog: suspend () -> List<SessionDetails>, progress: suspend () -> WorkoutProgress,
    showPrograms: () -> Unit, create: () -> Unit, start: (WorkoutProgram, List<ExerciseDefinition>) -> Unit) {
    var refresh by remember { mutableIntStateOf(0) }
    var today by remember { mutableStateOf(LocalDate.now()) }
    var recommendations by remember { mutableStateOf<List<WorkoutProgram>?>(null) }
    var noSavedPrograms by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(emptyList<SessionDetails>()) }
    var totals by remember { mutableStateOf<WorkoutProgress?>(null) }
    var error by remember { mutableIntStateOf(0) }
    var starting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose { }
    }
    LaunchedEffect(refresh) {
        try {
            loadExercises() // Installs reviewed defaults once; deleted programs stay deleted.
            history = sessionLog()
            val saved = programs.orderedPrograms()
            noSavedPrograms = saved.isEmpty()
            recommendations = homePrograms(saved, history)
            totals = progress()
        } catch (_: SQLiteException) { error = R.string.program_error }
    }
    fun launch(id: String) {
        if (starting) return
        starting = true
        scope.launch {
            try {
                val exercises = loadExercises()
                val current = programs.program(id)
                if (current == null || current.entries.isEmpty()) {
                    error = R.string.home_program_unavailable
                    refresh++
                } else start(current, exercises)
            } catch (_: SQLiteException) { error = R.string.program_error }
            finally { starting = false }
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
        if (error != 0) {
            Text(stringResource(error), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { error = 0; refresh++ }) { Text(stringResource(R.string.retry)) }
        }
        val cards = recommendations
        if (cards == null) {
            if (error == 0) CircularProgressIndicator()
        } else {
            val main = cards.firstOrNull()
            if (main == null) {
                Text(stringResource(if (noSavedPrograms) R.string.no_programs else R.string.no_startable_programs))
                Button(onClick = create) { Text(stringResource(R.string.new_program)) }
            } else {
                WorkoutFormCard {
                    Text(main.details.name, style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.home_exercises, main.entries.size))
                    Text(stringResource(R.string.program_rounds_summary, main.details.rounds))
                    Text(stringResource(R.string.estimate_minutes, (estimatedSeconds(main.entries, main.details.rounds) + 59) / 60))
                    ProgramStartButton(enabled = !starting) { launch(main.details.id) }
                }
            }
            totals?.let { WeeklyActivity(history, it, today, calendarWeek = true) }
            for (recent in cards.drop(1)) {
                OutlinedButton(onClick = { launch(recent.details.id) }, enabled = !starting) {
                    Text(stringResource(R.string.home_start_recent, recent.details.name))
                }
            }
        }
        TextButton(onClick = showPrograms) { Text(stringResource(R.string.all_programs)) }
    }
}
