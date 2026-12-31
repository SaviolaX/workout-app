package dev.saviola.personalworkout.exercises

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Column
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

@Composable
internal fun ArtworkDraftEditor(exercise: ExerciseDefinition, save: suspend (String, String?, String) -> Unit, close: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val images = remember(context) { ExerciseImages(context) }
    var draft by rememberSaveable { mutableStateOf<String?>(null) }
    var pending by rememberSaveable { mutableStateOf<Uri?>(null) }
    val currentKey = LocalArtworkOverrides.current[exercise.id]
    val expected = rememberSaveable { currentKey.orEmpty() }
    var error by rememberSaveable { mutableIntStateOf(0) }
    var closing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(LocalImagePicker) { uri ->
        if (uri != null) pending = uri
    }
    LaunchedEffect(pending) {
        val uri = pending ?: return@LaunchedEffect
        try {
            val previous = draft
            draft = images.stage(uri)
            error = 0
            previous?.let { withContext(NonCancellable) { images.discardDraft(it) } }
        } catch (failure: IOException) { error = failure.imageErrorMessage() }
        catch (_: SecurityException) { error = R.string.image_error }
        pending = null
    }
    fun cancel() {
        if (closing) return
        closing = true
        pending = null
        scope.launch {
            draft?.let { withContext(NonCancellable) { images.discardDraft(it) } }
            close()
        }
    }
    BackHandler { cancel() }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text(stringResource(R.string.change_artwork), style = MaterialTheme.typography.titleMedium)
        ExercisePicture(exercise.media, exercise.id, draft)
        if (draft != null) Text(stringResource(R.string.image_selected))
        if (pending != null) CircularProgressIndicator()
        if (error != 0) Text(stringResource(error), color = MaterialTheme.colorScheme.error)
        OutlinedButton(enabled = pending == null && !closing, onClick = {
            try { picker.launch(arrayOf("image/jpeg", "image/png")) }
            catch (_: ActivityNotFoundException) { error = R.string.image_error }
        }) { Text(stringResource(R.string.choose_image)) }
        Button(enabled = draft != null && pending == null && !closing, onClick = {
            val key = draft ?: return@Button
            if (closing) return@Button
            closing = true
            scope.launch {
                try {
                    save(exercise.id, expected.ifEmpty { null }, key)
                    close()
                } catch (_: dev.saviola.personalworkout.data.ArtworkBackupLimitException) { error = R.string.artwork_backup_limit }
                catch (_: IOException) { error = R.string.image_error }
                catch (_: dev.saviola.personalworkout.data.ExerciseChangedException) { error = R.string.exercise_changed }
                catch (_: android.database.sqlite.SQLiteException) { error = R.string.library_error }
                finally { closing = false }
            }
        }) { Text(stringResource(R.string.save)) }
        TextButton(enabled = !closing, onClick = ::cancel) { Text(stringResource(R.string.cancel_edit)) }
    }
}
