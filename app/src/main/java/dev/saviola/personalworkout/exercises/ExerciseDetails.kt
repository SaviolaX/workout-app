package dev.saviola.personalworkout.exercises

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import dev.saviola.personalworkout.domain.ExerciseDefinition

@Composable
internal fun ExerciseDetails(exercise: ExerciseDefinition, back: () -> Unit, edit: () -> Unit) {
    val builtin = catalog.find { it.id == exercise.id }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
            TextButton(onClick = back) { Text(stringResource(R.string.back_library)) }
            if (builtin == null) OutlinedButton(onClick = edit) { Text(stringResource(R.string.edit_item)) }
        }
        Text(builtin?.let { stringResource(it.name) } ?: exercise.name, style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.exercise_card_metadata, metadataLabel(exercise.category), metadataLabel(exercise.equipment)),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
            Box(Modifier.fillMaxWidth().padding(WorkoutSpacing.screen)) { ExercisePicture(exercise.media, exercise.id) }
        }
        Text(stringResource(R.string.exercise_instructions), style = MaterialTheme.typography.titleMedium)
        Text(builtin?.let { stringResource(it.cue) } ?: exercise.instructions, style = MaterialTheme.typography.bodyLarge)
        HorizontalDivider()
        Text(stringResource(R.string.exercise_tracking), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap),
            verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
            if (exercise.supportsTime) ModeBadge(R.string.timed)
            if (exercise.supportsReps) ModeBadge(R.string.reps)
        }
    }
}

@Composable
private fun ModeBadge(label: Int) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(stringResource(label), Modifier.padding(WorkoutSpacing.optionGap), style = MaterialTheme.typography.labelLarge)
    }
}
