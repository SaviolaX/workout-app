package dev.saviola.personalworkout.programs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import dev.saviola.personalworkout.domain.ExerciseDefinition
import dev.saviola.personalworkout.domain.WorkMode
import dev.saviola.personalworkout.exercises.catalog
import dev.saviola.personalworkout.exercises.LEGACY_REVERSE_LUNGE_ID

@Composable
private fun Field(label: Int, value: String, error: String? = null, change: (String) -> Unit) {
    OutlinedTextField(value, change, label = { Text(stringResource(label)) }, singleLine = true,
        isError = error != null, supportingText = error?.let { { Text(it) } },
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
private fun EditorCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(WorkoutSpacing.screen), verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
internal fun ProgramEditor(draft: ProgramDraft, exercises: List<ExerciseDefinition>,
    invalid: Boolean, change: (ProgramDraft) -> Unit, save: () -> Unit, cancel: () -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val missingName = invalid && draft.name.isBlank()
    LaunchedEffect(invalid) { if (invalid) list.scrollToItem(0) }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), state = list, verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
            if (invalid && !missingName) item { Text(stringResource(R.string.invalid_program), color = MaterialTheme.colorScheme.error) }
            item {
                EditorCard(stringResource(R.string.program_settings)) {
                    val nameError = if (missingName) stringResource(R.string.program_name_required) else null
                    Field(R.string.program_name, draft.name, nameError) { change(draft.copy(name = it)) }
                    Field(R.string.preparation, draft.preparation) { change(draft.copy(preparation = it)) }
                    Text(stringResource(R.string.preparation_hint), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Field(R.string.rounds, draft.rounds) { change(draft.copy(rounds = it)) }
                }
            }
            item {
                Text(stringResource(R.string.editor_exercises, draft.entries.size), style = MaterialTheme.typography.titleLarge)
                if (draft.entries.isEmpty()) Text(stringResource(R.string.empty_draft))
            }
            itemsIndexed(draft.entries, key = { _, entry -> entry.id }) { index, entry ->
                val exercise = exercises.find { it.id == entry.exerciseId }
                fun edit(updated: EntryDraft) {
                    change(draft.copy(entries = draft.entries.toMutableList().apply { set(index, updated) }))
                }
                val name = exercise?.let { exerciseName(it) } ?: entry.exerciseId
                EditorCard(stringResource(R.string.editor_entry_title, index + 1, name)) {
                    FlowRow {
                        for (offset in listOf(-1, 1)) {
                            Action(if (offset < 0) R.string.move_up else R.string.move_down, index + offset in draft.entries.indices) {
                                change(draft.copy(entries = draft.entries.toMutableList().apply { add(index + offset, removeAt(index)) }))
                            }
                        }
                    }
                    if (exercise?.supportsTime == true && exercise.supportsReps) {
                        FlowRow {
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
                    FlowRow {
                        Action(R.string.duplicate_program_item, exercise?.archived == false) {
                            change(draft.copy(entries = draft.entries.toMutableList().apply { add(index + 1, entry.copy(id = freshId())) }))
                        }
                        Action(R.string.remove_item) { change(draft.copy(entries = draft.entries - entry)) }
                    }
                }
            }
            item { Action(R.string.cancel_edit, click = cancel) }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Action(R.string.add_exercise) { picking = true }
                DropdownMenu(picking, onDismissRequest = { picking = false }) {
                    exercises.filterNot { it.archived || it.id == LEGACY_REVERSE_LUNGE_ID }.forEach { exercise ->
                        DropdownMenuItem(text = { Text(exerciseName(exercise)) }, onClick = {
                            val entry = if (exercise.supportsTime) EntryDraft(exercise.id)
                                else EntryDraft(exercise.id, mode = WorkMode.Repetitions, target = "10")
                            change(draft.copy(entries = draft.entries + entry))
                            // The settings and exercise count precede the numbered cards.
                            list.requestScrollToItem(2 + draft.entries.size)
                            picking = false
                        })
                    }
                }
            }
            Button(onClick = {
                if (invalid) list.requestScrollToItem(0)
                save()
            }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.save_program)) }
        }
    }
}
