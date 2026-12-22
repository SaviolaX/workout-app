package dev.saviola.personalworkout.history

import android.database.sqlite.SQLiteException
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.domain.SessionDetails
import dev.saviola.personalworkout.domain.WorkoutProgress
import dev.saviola.personalworkout.exercises.catalog
import java.text.NumberFormat

@Composable
internal fun ProgressView(load: suspend () -> WorkoutProgress, exercise: String?, select: (String?) -> Unit,
    close: () -> Unit, timestamp: (SessionDetails) -> String, openSession: (String) -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<WorkoutProgress?>(null) }
    var failed by remember(attempt) { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        try { result = load() } catch (_: SQLiteException) { failed = true }
    }
    TextButton(onClick = { if (exercise == null) close() else select(null) }) {
        Text(stringResource(if (exercise == null) R.string.back_history else R.string.back_progress))
    }
    val progress = result
    if (failed) {
        Text(stringResource(R.string.session_storage_error))
        Button(onClick = { attempt++ }) { Text(stringResource(R.string.retry)) }
        return
    }
    if (progress == null) {
        CircularProgressIndicator()
        return
    }
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale) { NumberFormat.getNumberInstance(locale) }
    val history = progress.exercises[exercise]
    LazyColumn {
        if (history == null || exercise == null) {
            item {
                Text(stringResource(R.string.workout_progress), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.progress_workouts, progress.completedWorkouts))
                Text(stringResource(R.string.progress_work, number.format(progress.workMillis / 1000.0)))
                if (progress.exercises.isEmpty()) Text(stringResource(R.string.no_exercise_progress))
            }
            items(progress.exercises.keys.toList(), key = { it }) { id ->
                TextButton(onClick = { select(id) }) {
                    Text(exerciseLabel(id, progress.exercises.getValue(id).first().exerciseName))
                }
            }
        } else {
            val maxSets = history.maxOf { it.completedSets }.coerceAtLeast(1)
            item {
                Text(exerciseLabel(exercise, history.first().exerciseName), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.progress_trend))
            }
            items(history, key = { it.session.id }) { row ->
                Column {
                    TextButton(onClick = { openSession(row.session.id) }) {
                        Text(stringResource(R.string.progress_session, timestamp(row.session), row.session.programName))
                    }
                    LinearProgressIndicator(progress = { row.completedSets.toFloat() / maxSets }, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.progress_sets, row.completedSets))
                    Text(stringResource(R.string.history_work, number.format(row.workMillis / 1000.0)))
                    row.confirmedReps?.let { Text(stringResource(R.string.history_reps, it)) }
                    row.heaviestRecordedKg?.let { Text(stringResource(R.string.progress_weight, number.format(it))) }
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun exerciseLabel(id: String, snapshot: String): String {
    val builtin = catalog.find { it.id == id && it.key == snapshot }
    return builtin?.let { stringResource(it.name) } ?: snapshot
}
