package dev.saviola.personalworkout.programs

import android.database.sqlite.SQLiteException
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import dev.saviola.personalworkout.domain.*
import kotlinx.coroutines.launch

internal class ProgramEditorState : ViewModel() {
    var draft by mutableStateOf<ProgramDraft?>(null)
}

@Composable
internal fun Programs(repository: ProgramRepository, loadExercises: suspend () -> List<ExerciseDefinition>,
    editor: ProgramEditorState, start: (WorkoutProgram, List<ExerciseDefinition>) -> Unit) {
    var programs by remember { mutableStateOf<List<ProgramDetails>?>(null) }
    var exercises by remember { mutableStateOf(emptyList<ExerciseDefinition>()) }
    var refresh by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableIntStateOf(0) }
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
    fun close() { editor.draft = null; error = 0 }
    val draft = editor.draft
    BackHandler(enabled = draft != null) { if (!busy) close() }
    if (error != 0) {
        Text(stringResource(error), color = MaterialTheme.colorScheme.error)
        if (error == R.string.program_error) Action(R.string.retry) { error = 0; refresh++ }
    }
    val saved = programs
    if (busy || saved == null) {
        if (error == 0) CircularProgressIndicator()
        return
    }
    if (draft != null) {
        ProgramEditor(draft, exercises, change = { editor.draft = it; error = 0 }, save = {
            val program = draft.validated()
            if (program == null) error = R.string.invalid_program
            else perform { repository.saveProgram(program); close() }
        }, cancel = ::close)
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
        item {
            if (saved.isEmpty()) Text(stringResource(R.string.no_programs))
            FilledTonalButton(onClick = { editor.draft = ProgramDraft() }) { Text(stringResource(R.string.create_program)) }
        }
        itemsIndexed(saved, key = { _, program -> program.id }) { index, details ->
            val copyName = stringResource(R.string.copy_name, details.name)
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(WorkoutSpacing.screen), verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                    Text(details.name, style = MaterialTheme.typography.titleLarge)
                    Button(onClick = {
                        perform {
                            repository.program(details.id)?.let {
                                if (it.entries.isEmpty()) error = R.string.empty_draft else start(it, exercises)
                            }
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.player_start)) }
                    FlowRow {
                        Action(R.string.edit_item) {
                            perform { editor.draft = repository.program(details.id)?.let(::ProgramDraft) }
                        }
                        Action(R.string.duplicate_program_item) {
                            perform { editor.draft = repository.program(details.id)?.let { ProgramDraft(it).duplicate(copyName) } }
                        }
                        Action(R.string.remove_item) { deleting = details }
                        Action(R.string.move_up, index > 0) { perform { repository.moveProgram(details.id, -1) } }
                        Action(R.string.move_down, index < saved.lastIndex) { perform { repository.moveProgram(details.id, 1) } }
                    }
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
