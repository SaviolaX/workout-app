package dev.saviola.personalworkout.exercises

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import dev.saviola.personalworkout.designsystem.WorkoutFormCard
import dev.saviola.personalworkout.domain.ExerciseDefinition

@Composable
internal fun ExerciseDetails(exercise: ExerciseDefinition, edit: () -> Unit, changeArtwork: () -> Unit,
    resetArtwork: suspend (String, String) -> Unit) {
    val builtin = catalog.find { it.id == exercise.id }
    Column(Modifier.padding(vertical = WorkoutSpacing.optionGap),
        verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.screen)) {
        if (builtin == null) OutlinedButton(onClick = edit) { Text(stringResource(R.string.edit_item)) }
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
            Box(Modifier.fillMaxWidth().padding(WorkoutSpacing.screen)) { ExercisePicture(exercise.media, exercise.id) }
        }
        OutlinedButton(onClick = changeArtwork) { Text(stringResource(R.string.change_artwork)) }
        LocalArtworkOverrides.current[exercise.id]?.let { replacement ->
            key(exercise.id, replacement) {
                ResetArtworkControl(builtin != null || exercise.media != null) { resetArtwork(exercise.id, replacement) }
            }
        }
        WorkoutFormCard {
            Text(stringResource(R.string.exercise_instructions), style = MaterialTheme.typography.titleMedium)
            Text(builtin?.let { stringResource(it.cue) } ?: exercise.instructions, style = MaterialTheme.typography.bodyLarge)
        }
        WorkoutFormCard {
            Text(stringResource(R.string.exercise_tracking), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap),
                verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                if (exercise.supportsTime) ModeBadge(R.string.timed)
                if (exercise.supportsReps) ModeBadge(R.string.reps)
            }
        }
    }
}

@Composable
private fun ResetArtworkControl(hasOriginal: Boolean, reset: suspend () -> Unit) {
    val scope = rememberCoroutineScope()
    var confirm by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableIntStateOf(0) }
    val action = stringResource(if (hasOriginal) R.string.restore_artwork else R.string.remove_image)
    OutlinedButton(onClick = { confirm = true }, enabled = !busy) { Text(action) }
    if (error != 0) Text(stringResource(error))
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        text = { Text(stringResource(if (hasOriginal) R.string.restore_artwork_message else R.string.remove_artwork_message)) },
        confirmButton = { TextButton(onClick = {
            if (!busy) {
                busy = true
                confirm = false
                error = 0
                scope.launch {
                    try { reset() }
                    catch (_: dev.saviola.personalworkout.data.ExerciseChangedException) { error = R.string.exercise_changed }
                    catch (_: android.database.sqlite.SQLiteException) { error = R.string.library_error }
                    finally { busy = false }
                }
            }
        }) { Text(action) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel_edit)) } })
}

@Composable
private fun ModeBadge(label: Int) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(stringResource(label), Modifier.padding(WorkoutSpacing.optionGap), style = MaterialTheme.typography.labelLarge)
    }
}
