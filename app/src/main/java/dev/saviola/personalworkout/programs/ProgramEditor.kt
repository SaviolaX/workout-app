package dev.saviola.personalworkout.programs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.domain.ExerciseDefinition
import dev.saviola.personalworkout.domain.WorkMode
import dev.saviola.personalworkout.exercises.catalog
import dev.saviola.personalworkout.exercises.LEGACY_REVERSE_LUNGE_ID

@Composable
private fun Field(label: Int, value: String, change: (String) -> Unit) {
    OutlinedTextField(value, change, label = { Text(stringResource(label)) }, singleLine = true,
        modifier = Modifier.fillMaxWidth())
}

@Composable
internal fun Action(label: Int, enabled: Boolean = true, click: () -> Unit) {
    TextButton(onClick = click, enabled = enabled) { Text(stringResource(label)) }
}

@Composable
private fun exerciseName(exercise: ExerciseDefinition): String {
    val item = catalog.find { it.id == exercise.id }
    return if (item == null) exercise.name else stringResource(item.name)
}

@Composable
internal fun ProgramEditor(draft: ProgramDraft, exercises: List<ExerciseDefinition>,
    change: (ProgramDraft) -> Unit, save: () -> Unit, cancel: () -> Unit) {
    var picking by remember { mutableStateOf(false) }
    LazyColumn {
        item {
            Field(R.string.program_name, draft.name) { change(draft.copy(name = it)) }
            Field(R.string.preparation, draft.preparation) { change(draft.copy(preparation = it)) }
            Text(stringResource(R.string.preparation_hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Field(R.string.rounds, draft.rounds) { change(draft.copy(rounds = it)) }
            if (draft.entries.isEmpty()) Text(stringResource(R.string.empty_draft))
        }
        itemsIndexed(draft.entries, key = { _, entry -> entry.id }) { index, entry ->
            val exercise = exercises.find { it.id == entry.exerciseId }
            fun edit(updated: EntryDraft) {
                change(draft.copy(entries = draft.entries.toMutableList().apply { set(index, updated) }))
            }
            HorizontalDivider()
            Text(exercise?.let { exerciseName(it) } ?: entry.exerciseId, style = MaterialTheme.typography.titleMedium)
            if (exercise?.supportsTime == true && exercise.supportsReps) {
                Row {
                    for (mode in WorkMode.entries) {
                        FilterChip(selected = entry.mode == mode, onClick = {
                            if (entry.mode != mode) edit(entry.copy(mode = mode, target = if (mode == WorkMode.Timed) "30" else "10"))
                        }, label = { Text(stringResource(if (mode == WorkMode.Timed) R.string.timed else R.string.reps)) })
                    }
                }
            }
            Field(if (entry.mode == WorkMode.Timed) R.string.seconds_target else R.string.rep_target, entry.target) { edit(entry.copy(target = it)) }
            Field(R.string.sets, entry.sets) { edit(entry.copy(sets = it)) }
            Field(R.string.rest, entry.rest) { edit(entry.copy(rest = it)) }
            Field(R.string.weight, entry.weight) { edit(entry.copy(weight = it)) }
            Field(R.string.entry_note, entry.note) { edit(entry.copy(note = it)) }
            Row {
                for (offset in listOf(-1, 1)) {
                    Action(if (offset < 0) R.string.move_up else R.string.move_down, index + offset in draft.entries.indices) {
                        change(draft.copy(entries = draft.entries.toMutableList().apply { add(index + offset, removeAt(index)) }))
                    }
                }
            }
            Row {
                Action(R.string.duplicate_program_item, exercise?.archived == false) {
                    change(draft.copy(entries = draft.entries.toMutableList().apply { add(index + 1, entry.copy(id = freshId())) }))
                }
                Action(R.string.remove_item) { change(draft.copy(entries = draft.entries - entry)) }
            }
        }
        item {
            Box {
                Action(R.string.add_exercise) { picking = true }
                DropdownMenu(picking, onDismissRequest = { picking = false }) {
                    exercises.filterNot { it.archived || it.id == LEGACY_REVERSE_LUNGE_ID }.forEach { exercise ->
                        DropdownMenuItem(text = { Text(exerciseName(exercise)) }, onClick = {
                            val entry = if (exercise.supportsTime) EntryDraft(exercise.id)
                                else EntryDraft(exercise.id, mode = WorkMode.Repetitions, target = "10")
                            change(draft.copy(entries = draft.entries + entry))
                            picking = false
                        })
                    }
                }
            }
            Row {
                Button(onClick = save) { Text(stringResource(R.string.save_program)) }
                Action(R.string.cancel_edit, click = cancel)
            }
        }
    }
}
