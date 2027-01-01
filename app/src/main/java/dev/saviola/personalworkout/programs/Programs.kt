package dev.saviola.personalworkout.programs

import android.database.sqlite.SQLiteException
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.saviola.personalworkout.WorkoutSheet
import androidx.lifecycle.ViewModel
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import dev.saviola.personalworkout.domain.*
import kotlinx.coroutines.launch

internal class ProgramEditorState : ViewModel() {
    var draft by mutableStateOf<ProgramDraft?>(null)
    var preview by mutableStateOf<WorkoutProgram?>(null)
    var replacement by mutableStateOf<ProgramDraft?>(null)
    private var original: ProgramDraft? = null
    val hasUnsavedChanges get() = draft != null && draft != original

    fun open(value: ProgramDraft) {
        preview = null
        original = value
        draft = value
    }

    fun close() {
        preview = null
        draft = null
        replacement = null
        original = null
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun Programs(repository: ProgramRepository, loadExercises: suspend () -> List<ExerciseDefinition>,
    editor: ProgramEditorState, builder: Boolean, showBuilder: () -> Unit, showPrograms: () -> Unit, notify: (Int) -> Unit,
    start: (WorkoutProgram, List<ExerciseDefinition>) -> Unit) {
    var programs by remember { mutableStateOf<List<WorkoutProgram>?>(null) }
    var exercises by remember { mutableStateOf(emptyList<ExerciseDefinition>()) }
    var refresh by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember(editor.draft?.id) { mutableIntStateOf(0) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    LaunchedEffect(refresh) {
        try {
            exercises = loadExercises()
            programs = repository.orderedPrograms()
        } catch (_: SQLiteException) { error = R.string.program_error }
    }
    fun perform(operation: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = 0
        scope.launch {
            try {
                operation()
                programs = repository.orderedPrograms()
            } catch (_: IllegalArgumentException) { error = R.string.exercise_unavailable }
            catch (_: SQLiteException) { error = R.string.program_error }
            finally { busy = false }
        }
    }
    fun close() { editor.close(); error = 0; showPrograms() }
    fun open(value: ProgramDraft) { editor.open(value); showBuilder() }
    fun requestOpen(value: ProgramDraft) {
        if (editor.hasUnsavedChanges) editor.replacement = value else open(value)
    }
    val draft = editor.draft.takeIf { builder }

    if (error != 0 && error != R.string.invalid_program) {
        Text(stringResource(error), color = MaterialTheme.colorScheme.error)
        if (error == R.string.program_error) Action(R.string.retry) { error = 0; refresh++ }
    }
    fun save(value: ProgramDraft) {
        val program = value.validated()
        if (program == null) error = R.string.invalid_program
        else perform { repository.saveProgram(program); notify(R.string.program_saved_notice); close() }
    }
    editor.replacement?.let { replacement ->
        AlertDialog(onDismissRequest = { editor.replacement = null },
            title = { Text(stringResource(R.string.replace_draft)) },
            confirmButton = { Action(R.string.discard_draft) { editor.replacement = null; open(replacement) } },
            dismissButton = { Action(R.string.keep_draft) { editor.replacement = null } })
    }
    val saved = programs
    if (busy || saved == null) {
        if (error == 0) CircularProgressIndicator()
        return
    }
    if (draft != null) {
        var confirmExit by rememberSaveable(draft.id) { mutableStateOf(false) }
        fun leaveEditor() { if (editor.hasUnsavedChanges) confirmExit = true else close() }
        BackHandler(onBack = ::leaveEditor)
        if (confirmExit) AlertDialog(onDismissRequest = { confirmExit = false },
            title = { Text(stringResource(R.string.discard_program_edits)) },
            confirmButton = { Action(R.string.discard_draft, click = ::close) },
            dismissButton = { Action(R.string.continue_editing) { confirmExit = false } })
        ProgramEditor(draft, exercises, invalid = error == R.string.invalid_program, change = { updated ->
            editor.draft = updated
            if (error != R.string.invalid_program || draft.name.isNotBlank() || updated.name.isNotBlank()) error = 0
        }, save = { save(draft) }, cancel = ::leaveEditor)
        return
    }
    fun startProgram(program: WorkoutProgram) {
        if (program.entries.isEmpty()) error = R.string.empty_draft else {
            editor.preview = null
            start(program, exercises)
        }
    }
    editor.preview?.takeIf { editor.replacement == null && deletingId == null }?.let { program ->
        val dismiss = { editor.preview = null }
        WorkoutSheet(R.string.program_details, R.string.close_program_details, dismiss) {
            ProgramPreview(program, exercises, delete = { deletingId = program.details.id }, start = { startProgram(program) }, edit = { requestOpen(ProgramDraft(program)) })
        }
    }
    LazyColumn(state = listState, contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (saved.isNotEmpty()) item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.saved_program_count, saved.size), Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FilledTonalButton(onClick = { requestOpen(ProgramDraft()) }, shape = RoundedCornerShape(14.dp)) {
                    Icon(painterResource(R.drawable.nav_create), null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.new_program))
                }
            }
        }
        if (saved.isEmpty()) item {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(WorkoutSpacing.screen), verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                    Text(stringResource(R.string.no_programs), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.create_program_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        itemsIndexed(saved, key = { _, program -> program.details.id }) { index, program ->
            val details = program.details
            val copyName = stringResource(R.string.copy_name, details.name)
            OutlinedCard(modifier = Modifier.fillMaxWidth().testTag(details.id), shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                            Box(Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp), contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.program_index, index + 1), fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(details.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.program_rounds_summary, details.rounds),
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Box {
                            var expanded by remember { mutableStateOf(false) }
                            IconButton(onClick = { expanded = true }) {
                                Icon(painterResource(R.drawable.more_vertical),
                                    contentDescription = stringResource(R.string.program_actions, details.name))
                            }
                            DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                                fun select(action: () -> Unit) { expanded = false; action() }
                                DropdownMenuItem(text = { Text(stringResource(R.string.edit_item)) }, onClick = {
                                    select { perform { repository.program(details.id)?.let { requestOpen(ProgramDraft(it)) } } }
                                })
                                DropdownMenuItem(text = { Text(stringResource(R.string.duplicate_program_item)) }, onClick = {
                                    select { perform { repository.program(details.id)?.let { requestOpen(ProgramDraft(it).duplicate(copyName)) } } }
                                })
                                DropdownMenuItem(text = { Text(stringResource(R.string.move_up)) }, enabled = index > 0,
                                    onClick = { select { perform { repository.moveProgram(details.id, -1) } } })
                                DropdownMenuItem(text = { Text(stringResource(R.string.move_down)) }, enabled = index < saved.lastIndex,
                                    onClick = { select { perform { repository.moveProgram(details.id, 1) } } })
                                DropdownMenuItem(text = { Text(stringResource(R.string.remove_item)) },
                                    onClick = { select { deletingId = details.id } })
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap),
                        verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                        val seconds = estimatedSeconds(program.entries, details.rounds)
                        ProgramBadge(stringResource(R.string.estimate_minutes, (seconds + 59) / 60), emphasized = true)
                        ProgramBadge(stringResource(R.string.program_countdown_chip, details.preparationSeconds))
                    }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                        ProgramStartButton(Modifier.weight(1f)) { perform { repository.program(details.id)?.let(::startProgram) } }
                        OutlinedButton(onClick = { perform { editor.preview = repository.program(details.id) } },
                            modifier = Modifier.weight(1f).heightIn(min = WorkoutSpacing.minimumTarget)) {
                            Text(stringResource(R.string.program_details))
                        }
                    }
                }
            }
        }
    }
    saved.find { it.details.id == deletingId }?.details?.let { program ->
        AlertDialog(onDismissRequest = { deletingId = null }, title = { Text(stringResource(R.string.delete_program, program.name)) },
            confirmButton = {
                TextButton(onClick = {
                    perform {
                        repository.deleteProgram(program.id)
                        if (editor.draft?.id == program.id) editor.close() else editor.preview = null
                        deletingId = null
                        notify(R.string.program_removed_notice)
                    }
                }) { Text(stringResource(R.string.remove_item), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { Action(R.string.cancel_edit) { deletingId = null } })
    }
}

@Composable
internal fun ProgramBadge(text: String, emphasized: Boolean = false) {
    val palette = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraLarge,
        color = if (emphasized) palette.secondaryContainer else palette.surfaceContainer,
        contentColor = if (emphasized) palette.onSecondaryContainer else palette.onSurfaceVariant) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun ProgramStartButton(modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = WorkoutSpacing.minimumTarget),
        shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer)) {
        Icon(painterResource(R.drawable.start_program), null, Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.player_start), fontWeight = FontWeight.Bold)
    }
}
