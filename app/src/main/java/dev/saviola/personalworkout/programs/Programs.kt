package dev.saviola.personalworkout.programs

import android.database.sqlite.SQLiteException
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import dev.saviola.personalworkout.domain.*
import kotlinx.coroutines.launch

internal class ProgramEditorState : ViewModel() {
    var draft by mutableStateOf<ProgramDraft?>(null)
    private var original: ProgramDraft? = null
    val hasUnsavedChanges get() = draft != null && draft != original

    fun open(value: ProgramDraft) {
        original = value
        draft = value
    }

    fun close() {
        draft = null
        original = null
    }
}

@Composable
internal fun Programs(repository: ProgramRepository, loadExercises: suspend () -> List<ExerciseDefinition>,
    editor: ProgramEditorState, askToSave: Boolean, dismissSavePrompt: () -> Unit,
    start: (WorkoutProgram, List<ExerciseDefinition>) -> Unit) {
    var programs by remember { mutableStateOf<List<ProgramDetails>?>(null) }
    var exercises by remember { mutableStateOf(emptyList<ExerciseDefinition>()) }
    var refresh by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember(editor.draft?.id) { mutableIntStateOf(0) }
    var deleting by remember { mutableStateOf<ProgramDetails?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(refresh) {
        try {
            exercises = loadExercises()
            programs = repository.programs()
        } catch (_: SQLiteException) { error = R.string.program_error }
    }
    fun perform(operation: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = 0
        scope.launch {
            try {
                operation()
                programs = repository.programs()
            } catch (_: IllegalArgumentException) { error = R.string.exercise_unavailable }
            catch (_: SQLiteException) { error = R.string.program_error }
            finally { busy = false }
        }
    }
    fun close() { editor.close(); error = 0 }
    val draft = editor.draft
    BackHandler(enabled = draft != null) { if (!busy) close() }
    if (error != 0 && error != R.string.invalid_program) {
        Text(stringResource(error), color = MaterialTheme.colorScheme.error)
        if (error == R.string.program_error) Action(R.string.retry) { error = 0; refresh++ }
    }
    fun save(value: ProgramDraft) {
        val program = value.validated()
        if (program == null) error = R.string.invalid_program
        else perform { repository.saveProgram(program); close() }
    }
    if (draft != null && askToSave && !busy) {
        AlertDialog(onDismissRequest = dismissSavePrompt,
            title = { Text(stringResource(R.string.save_program_prompt)) },
            confirmButton = { Action(R.string.save) { dismissSavePrompt(); save(draft) } },
            dismissButton = { Action(R.string.dont_save) { dismissSavePrompt(); close() } })
    }
    val saved = programs
    if (busy || saved == null) {
        if (error == 0) CircularProgressIndicator()
        return
    }
    if (draft != null) {
        ProgramEditor(draft, exercises, invalid = error == R.string.invalid_program, change = { updated ->
            editor.draft = updated
            if (error != R.string.invalid_program || draft.name.isNotBlank() || updated.name.isNotBlank()) error = 0
        }, save = { save(draft) }, cancel = ::close)
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
        if (saved.isEmpty()) item {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(WorkoutSpacing.screen), verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                    Text(stringResource(R.string.no_programs), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.create_program_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        itemsIndexed(saved, key = { _, program -> program.id }) { index, details ->
            val copyName = stringResource(R.string.copy_name, details.name)
            OutlinedCard(modifier = Modifier.fillMaxWidth().testTag(details.id)) {
                Column(Modifier.padding(WorkoutSpacing.screen), verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(details.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        Box {
                            var expanded by remember { mutableStateOf(false) }
                            IconButton(onClick = { expanded = true }) {
                                Icon(painterResource(R.drawable.more_vertical),
                                    contentDescription = stringResource(R.string.program_actions, details.name))
                            }
                            DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                                fun select(action: () -> Unit) { expanded = false; action() }
                                DropdownMenuItem(text = { Text(stringResource(R.string.edit_item)) }, onClick = {
                                    select { perform { repository.program(details.id)?.let { editor.open(ProgramDraft(it)) } } }
                                })
                                DropdownMenuItem(text = { Text(stringResource(R.string.duplicate_program_item)) }, onClick = {
                                    select { perform { repository.program(details.id)?.let { editor.open(ProgramDraft(it).duplicate(copyName)) } } }
                                })
                                DropdownMenuItem(text = { Text(stringResource(R.string.move_up)) }, enabled = index > 0,
                                    onClick = { select { perform { repository.moveProgram(details.id, -1) } } })
                                DropdownMenuItem(text = { Text(stringResource(R.string.move_down)) }, enabled = index < saved.lastIndex,
                                    onClick = { select { perform { repository.moveProgram(details.id, 1) } } })
                                HorizontalDivider()
                                DropdownMenuItem(text = { Text(stringResource(R.string.remove_item)) },
                                    onClick = { select { deleting = details } })
                            }
                        }
                    }
                    Button(onClick = {
                        perform {
                            repository.program(details.id)?.let {
                                if (it.entries.isEmpty()) error = R.string.empty_draft else start(it, exercises)
                            }
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.player_start)) }
                }
            }
        }
    }
    deleting?.let { program ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text(stringResource(R.string.delete_program, program.name)) },
            confirmButton = { Action(R.string.remove_item) { deleting = null; perform { repository.deleteProgram(program.id) } } },
            dismissButton = { Action(R.string.cancel_edit) { deleting = null } })
    }
}
