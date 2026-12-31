package dev.saviola.personalworkout.exercises

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteException
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import dev.saviola.personalworkout.designsystem.WorkoutFormCard
import dev.saviola.personalworkout.designsystem.WorkoutSaveButton
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.data.ExerciseImages
import dev.saviola.personalworkout.domain.ExerciseDefinition
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

internal fun IOException.imageErrorMessage(): Int = when (this) {
    is dev.saviola.personalworkout.data.ImageFileTooLargeException -> R.string.image_file_too_large
    is dev.saviola.personalworkout.data.ImageDimensionsExceededException -> R.string.image_dimensions_exceeded
    is dev.saviola.personalworkout.data.GifDimensionsExceededException -> R.string.gif_dimensions_exceeded
    is dev.saviola.personalworkout.data.WebpDimensionsExceededException -> R.string.webp_dimensions_exceeded
    else -> R.string.image_error
}

internal object LocalImagePicker : ActivityResultContracts.OpenDocument() {
    val formats get() = arrayOf("image/jpeg", "image/png", "image/gif", "image/webp")
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

@Composable
internal fun CustomExerciseEditor(original: ExerciseDefinition?, save: suspend (ExerciseDefinition?, ExerciseDefinition) -> Unit,
    done: () -> Unit, cancel: () -> Unit) {
    val context = LocalContext.current
    val resources = context.resources
    val scope = rememberCoroutineScope()
    val id = rememberSaveable { original?.id ?: "custom:${UUID.randomUUID()}" }
    var name by rememberSaveable { mutableStateOf(original?.name.orEmpty()) }
    var instructions by rememberSaveable { mutableStateOf(original?.instructions.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(original?.category ?: "strength") }
    var equipment by rememberSaveable { mutableStateOf(original?.equipment ?: "bodyweight") }
    var timed by rememberSaveable { mutableStateOf(original?.supportsTime ?: true) }
    var reps by rememberSaveable { mutableStateOf(original?.supportsReps ?: true) }
    var hold by rememberSaveable { mutableStateOf(original?.isStatic ?: false) }
    var selected by rememberSaveable { mutableStateOf<Uri?>(null) }
    var archive by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(LocalImagePicker) { uri ->
        if (uri != null) { selected = uri; error = 0 }
    }
    fun submit(archived: Boolean) {
        if (busy) return
        busy = true
        val definition = ExerciseDefinition(id, name.trim(), instructions.trim(), category, equipment,
            hold, timed, reps, original?.media, archived)
        val source = selected.takeIf { original == null }
        scope.launch {
            try {
                withContext(NonCancellable) {
                    val images = ExerciseImages(context)
                    val imported = source?.let { images.import(it) }
                    var committed = false
                    try {
                        val updated = definition.copy(media = imported ?: definition.media)
                        save(original, updated)
                        committed = true
                    } finally {
                        if (!committed && imported != null) images.remove(imported)
                    }
                }
                done()
            } catch (failure: IOException) { error = failure.imageErrorMessage() }
            catch (_: SecurityException) { error = R.string.image_error }
            catch (_: SQLiteException) { error = R.string.library_error }
            catch (_: dev.saviola.personalworkout.data.ExerciseChangedException) { error = R.string.exercise_changed }
            catch (_: IllegalArgumentException) { error = R.string.mode_in_use }
            finally { busy = false }
        }
    }
    BackHandler { if (!busy) cancel() }
    val valid = name.isNotBlank() && instructions.isNotBlank() && (timed || reps)
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
        WorkoutFormCard {
            Text(stringResource(if (original == null) R.string.create_exercise else R.string.edit_item), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(name, { name = it }, modifier = Modifier.fillMaxWidth(), enabled = !busy, singleLine = true, label = { Text(stringResource(R.string.exercise_name)) })
            OutlinedTextField(instructions, { instructions = it }, modifier = Modifier.fillMaxWidth(), enabled = !busy, label = { Text(stringResource(R.string.exercise_instructions)) })
        }
        WorkoutFormCard {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                val categories = exerciseCategories
                val tools = exerciseEquipment
                FilterMenu(R.string.all_categories, categories, categories.find { resources.getResourceEntryName(it) == category } ?: 0,
                    includeAll = false) { category = resources.getResourceEntryName(it) }
                FilterMenu(R.string.all_equipment, tools, tools.find { resources.getResourceEntryName(it) == equipment } ?: 0,
                    includeAll = false) { equipment = resources.getResourceEntryName(it) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                FilterChip(hold, { hold = !hold }, { Text(stringResource(R.string.static_exercise)) }, enabled = !busy)
                FilterChip(timed, { timed = !timed }, { Text(stringResource(R.string.timed)) }, enabled = !busy)
                FilterChip(reps, { reps = !reps }, { Text(stringResource(R.string.reps)) }, enabled = !busy)
            }
        }
        WorkoutFormCard {
            if (selected != null) Text(stringResource(R.string.image_selected))
            else ExercisePicture(original?.media, id)
            if (original == null) TextButton(enabled = !busy, onClick = {
                try { picker.launch(LocalImagePicker.formats) }
                catch (_: android.content.ActivityNotFoundException) { error = R.string.image_error }
            }) { Text(stringResource(R.string.choose_image)) }
            if (selected != null) TextButton(enabled = !busy, onClick = {
                selected = null; error = 0
            }) { Text(stringResource(R.string.discard_image_selection)) }
        }
        if (error != 0) Text(stringResource(error), color = MaterialTheme.colorScheme.error)
        WorkoutSaveButton(stringResource(R.string.save_exercise), { submit(false) }, Modifier.fillMaxWidth(), enabled = valid && !busy)
        if (original != null) TextButton(enabled = valid && !busy, onClick = { archive = true }) { Text(stringResource(R.string.archive_exercise)) }
        TextButton(enabled = !busy, onClick = cancel) { Text(stringResource(R.string.cancel_edit)) }
    }
    if (archive) AlertDialog(onDismissRequest = { archive = false }, text = { Text(stringResource(R.string.archive_effect)) },
        confirmButton = { TextButton(onClick = { archive = false; submit(true) }) { Text(stringResource(R.string.archive_exercise)) } },
        dismissButton = { TextButton(onClick = { archive = false }) { Text(stringResource(R.string.cancel_edit)) } })
}
