package dev.saviola.personalworkout.programs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import dev.saviola.personalworkout.designsystem.WorkoutFormCard
import dev.saviola.personalworkout.designsystem.WorkoutSaveButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import dev.saviola.personalworkout.domain.ExerciseDefinition
import dev.saviola.personalworkout.domain.WorkMode
import dev.saviola.personalworkout.WorkoutSheet
import androidx.compose.runtime.saveable.rememberSaveable
import dev.saviola.personalworkout.exercises.ExerciseBrowser
import dev.saviola.personalworkout.exercises.ExerciseThumbnail
import dev.saviola.personalworkout.exercises.catalog

@Composable
private fun Field(label: Int, value: String, error: String? = null, change: (String) -> Unit) {
    OutlinedTextField(value, change, label = { Text(stringResource(label)) }, singleLine = true,
        isError = error != null, supportingText = error?.let { { Text(it) } },
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
}

@Composable
internal fun Action(label: Int, enabled: Boolean = true, click: () -> Unit) {
    OutlinedButton(onClick = click, enabled = enabled) {
        if (label == R.string.add_exercise) {
            Icon(androidx.compose.ui.res.painterResource(R.drawable.nav_create), null, Modifier.size(16.dp))
            Spacer(Modifier.width(WorkoutSpacing.optionGap))
        }
        Text(stringResource(label))
    }
}

@Composable
internal fun exerciseName(exercise: ExerciseDefinition): String {
    val item = catalog.find { it.id == exercise.id }
    return if (item == null) exercise.name else stringResource(item.name)
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun EntryCard(title: String, exercise: ExerciseDefinition?, expanded: Boolean, toggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit) {
    val state = stringResource(if (expanded) R.string.entry_expanded else R.string.entry_collapsed)
    WorkoutFormCard {
        Row(Modifier.fillMaxWidth().heightIn(min = WorkoutSpacing.minimumTarget)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = toggle).semantics { stateDescription = state },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
            if (exercise != null) {
                Surface(modifier = Modifier.size(52.dp), shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer) {
                    ExerciseThumbnail(exercise.id, exercise.media)
                }
            }
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
        }
        if (expanded) content()
    }
}

@Composable
internal fun ProgramEditor(draft: ProgramDraft, exercises: List<ExerciseDefinition>,
    invalid: Boolean, change: (ProgramDraft) -> Unit, save: () -> Unit, cancel: () -> Unit) {
    val list = rememberLazyListState()
    var adding by rememberSaveable(draft.id) { mutableStateOf(false) }
    var expandedId by rememberSaveable(draft.id) { mutableStateOf<String?>(null) }
    if (adding) {
        fun appendExercise(id: String) {
            val exercise = exercises.first { it.id == id }
            val entry = if (exercise.supportsTime) EntryDraft(id)
                else EntryDraft(id, mode = WorkMode.Repetitions, target = "10")
            change(draft.copy(entries = draft.entries + entry))
        }
        WorkoutSheet(R.string.add_exercise, R.string.close_picker, { adding = false }, height = .88f) {
            Box(Modifier.weight(1f)) {
                ExerciseBrowser(exercises, onOpen = { id ->
                    appendExercise(id)
                    list.requestScrollToItem(2 + draft.entries.size)
                    adding = false
                }, cardAction = { id, name ->
                    val added = draft.entries.any { it.exerciseId == id }
                    val description = stringResource(if (added) R.string.picker_added_name else R.string.picker_add_name, name)
                    FilledTonalButton(onClick = { appendExercise(id) }, enabled = !added,
                        modifier = Modifier.semantics { contentDescription = description }) {
                        Text(stringResource(if (added) R.string.picker_added else R.string.picker_add))
                    }
                })
            }
            WorkoutSaveButton(stringResource(R.string.picker_done, draft.entries.size), onClick = { adding = false },
                modifier = Modifier.fillMaxWidth().padding(vertical = WorkoutSpacing.optionGap))
        }
    }
    val missingName = invalid && draft.name.isBlank()
    LaunchedEffect(invalid) { if (invalid) list.scrollToItem(0) }
    Column(Modifier.fillMaxSize()) {
        Action(R.string.cancel_edit, click = cancel)
        LazyColumn(Modifier.weight(1f), state = list, verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
            if (invalid && !missingName) item { Text(stringResource(R.string.invalid_program), color = MaterialTheme.colorScheme.error) }
            item {
                WorkoutFormCard {
                    Text(stringResource(R.string.program_settings), style = MaterialTheme.typography.titleMedium)
                    val nameError = if (missingName) stringResource(R.string.program_name_required) else null
                    remember(draft.entries, draft.rounds) { draft.estimatedSeconds() }?.let { seconds ->
                        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(stringResource(R.string.estimate_minutes, (seconds + 59) / 60),
                                Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge)
                        }
                    }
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
                EntryCard(stringResource(R.string.editor_entry_title, index + 1, name), exercise, expandedId == entry.id,
                    toggle = { expandedId = if (expandedId == entry.id) null else entry.id }) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                        for (offset in listOf(-1, 1)) {
                            Action(if (offset < 0) R.string.move_up else R.string.move_down, index + offset in draft.entries.indices) {
                                change(draft.copy(entries = draft.entries.toMutableList().apply { add(index + offset, removeAt(index)) }))
                            }
                        }
                    }
                    ExercisePicker(R.string.replace_exercise, exercises.filter { !it.archived && it.id != entry.exerciseId }) { replacement ->
                        val mode = when {
                            !replacement.supportsTime -> WorkMode.Repetitions
                            !replacement.supportsReps -> WorkMode.Timed
                            else -> entry.mode
                        }
                        val target = if (mode == entry.mode) entry.target else if (mode == WorkMode.Timed) "30" else "10"
                        edit(entry.copy(exerciseId = replacement.id, mode = mode, target = target))
                    }
                    if (exercise?.supportsTime == true && exercise.supportsReps) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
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
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                        Action(R.string.duplicate_program_item, exercise?.archived == false) {
                            change(draft.copy(entries = draft.entries.toMutableList().apply { add(index + 1, entry.copy(id = freshId())) }))
                        }
                        Action(R.string.remove_item) { change(draft.copy(entries = draft.entries - entry)) }
                    }
                }
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(vertical = WorkoutSpacing.optionGap), horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Action(R.string.add_exercise, enabled = exercises.any { !it.archived }) { adding = true }
            }
            WorkoutSaveButton(stringResource(R.string.save_program), onClick = {
                if (invalid) list.requestScrollToItem(0)
                save()
            }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ExercisePicker(label: Int, choices: List<ExerciseDefinition>, select: (ExerciseDefinition) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Action(label, choices.isNotEmpty()) { expanded = true }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            choices.forEach { exercise ->
                DropdownMenuItem(text = { Text(exerciseName(exercise)) }, onClick = {
                    expanded = false
                    select(exercise)
                })
            }
        }
    }
}
