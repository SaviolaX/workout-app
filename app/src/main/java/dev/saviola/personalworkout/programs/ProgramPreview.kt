package dev.saviola.personalworkout.programs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.designsystem.WorkoutFormCard
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import dev.saviola.personalworkout.domain.ExerciseDefinition
import dev.saviola.personalworkout.domain.WorkMode
import dev.saviola.personalworkout.domain.WorkoutProgram
import androidx.compose.ui.unit.dp
import dev.saviola.personalworkout.exercises.ExerciseThumbnail
import dev.saviola.personalworkout.domain.estimatedSeconds
import java.text.NumberFormat

@Composable
internal fun ProgramPreview(program: WorkoutProgram, exercises: List<ExerciseDefinition>,
    delete: () -> Unit, start: () -> Unit, edit: () -> Unit) {
    val byId = remember(exercises) { exercises.associateBy { it.id } }
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale) { NumberFormat.getNumberInstance(locale) }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = WorkoutSpacing.optionGap),
            verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
            item {
                Column(Modifier.padding(vertical = WorkoutSpacing.optionGap),
                    verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                    Text(program.details.name, style = MaterialTheme.typography.headlineMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap),
                        verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                        val seconds = estimatedSeconds(program.entries, program.details.rounds)
                        ProgramBadge(stringResource(R.string.estimate_clock, seconds / 60, seconds % 60), emphasized = true)
                        ProgramBadge(stringResource(R.string.program_rounds_summary, program.details.rounds))
                    }
                    if (program.entries.isEmpty()) Text(stringResource(R.string.empty_draft))
                }
            }
            itemsIndexed(program.entries, key = { _, entry -> entry.id }) { index, entry ->
                WorkoutFormCard {
                    val exercise = byId[entry.exerciseId]
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                        Surface(Modifier.size(56.dp), shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer) {
                            ExerciseThumbnail(entry.exerciseId, exercise?.media)
                        }
                        val name = exercise?.let { exerciseName(it) } ?: entry.exerciseId
                        Column {
                            Text(stringResource(R.string.editor_entry_title, index + 1, name), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(if (entry.mode == WorkMode.Timed) R.string.player_seconds else R.string.player_target, entry.target),
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap),
                        verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                        ProgramBadge(stringResource(R.string.preview_sets, entry.sets))
                        ProgramBadge(stringResource(R.string.preview_rest, entry.restSeconds))
                        entry.weightKg?.let { ProgramBadge(stringResource(R.string.preview_weight, number.format(it))) }
                    }
                    entry.note?.takeIf { it.isNotBlank() }?.let { Text(it) }
                }
            }
            item {
                TextButton(onClick = delete) { Text(stringResource(R.string.remove_item), color = MaterialTheme.colorScheme.error) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = WorkoutSpacing.optionGap), horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
            ProgramStartButton(Modifier.weight(1f), enabled = program.entries.isNotEmpty(), onClick = start)
            OutlinedButton(onClick = edit, modifier = Modifier.weight(1f).heightIn(min = WorkoutSpacing.minimumTarget)) {
                Text(stringResource(R.string.edit_item))
            }
        }
    }
}
