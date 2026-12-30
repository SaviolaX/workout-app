package dev.saviola.personalworkout.settings

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.data.BackupPreview
import dev.saviola.personalworkout.data.MissingBundledArtwork
import dev.saviola.personalworkout.data.WorkoutBackups
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.DateTimeException

private object CreateBackup : ActivityResultContracts.CreateDocument("application/zip") {
    override fun createIntent(context: Context, input: String): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

private object OpenBackup : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

internal class BackupState(private val backups: WorkoutBackups, private val resolver: ContentResolver) : ViewModel() {
    var preview by mutableStateOf<BackupPreview?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableIntStateOf(0)
        private set

    fun dismiss() { preview = null }

    fun export(uri: Uri) = runOperation(R.string.backup_export_error) {
        require(uri.scheme == "content")
        backups.export { resolver.openOutputStream(uri, "wt") ?: throw IOException("Unavailable document") }
        message = R.string.backup_exported
    }

    fun inspect(uri: Uri) = runOperation(R.string.backup_read_error) {
        require(uri.scheme == "content")
        preview = backups.preview { resolver.openInputStream(uri) ?: throw IOException("Unavailable document") }
    }

    fun confirm(afterRestore: () -> Unit) {
        val selected = preview ?: return
        runOperation(R.string.backup_restore_error) {
            backups.restore(selected)
            preview = null
            afterRestore()
            message = R.string.backup_restored
        }
    }

    private fun runOperation(error: Int, operation: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = 0
        viewModelScope.launch {
            try {
                operation()
            } catch (_: IOException) { message = error }
            catch (_: MissingBundledArtwork) { preview = null; message = R.string.backup_missing_artwork_exercise }
            catch (_: IllegalArgumentException) { message = error }
            catch (_: DateTimeException) { message = error }
            catch (_: SQLiteException) { message = error }
            catch (_: SecurityException) { message = error }
            finally {
                if (message == error) preview = null
                busy = false
            }
        }
    }
}

@Composable
internal fun BackupControls(state: BackupState, afterRestore: () -> Unit) {
    val create = rememberLauncherForActivityResult(CreateBackup) { it?.let(state::export) }
    val open = rememberLauncherForActivityResult(OpenBackup) { it?.let(state::inspect) }
    Text(stringResource(R.string.workout_backup), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.backup_local_hint), style = MaterialTheme.typography.bodyMedium)
    TextButton(onClick = { create.launch("workout-backup.zip") }) { Text(stringResource(R.string.export_backup)) }
    TextButton(onClick = { open.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.open_backup)) }
    if (state.message != 0) Text(stringResource(state.message))
    val preview = state.preview
    if (state.busy) {
        AlertDialog(onDismissRequest = {}, text = { Text(stringResource(R.string.backup_working)) },
            confirmButton = {})
    } else if (preview != null) {
        AlertDialog(onDismissRequest = state::dismiss,
            title = { Text(stringResource(R.string.backup_preview)) },
            text = { Text(stringResource(R.string.backup_replace_details, preview.programs, preview.exercises,
                preview.sessions, preview.images)) },
            confirmButton = { Button(onClick = { state.confirm(afterRestore) }) { Text(stringResource(R.string.replace_data)) } },
            dismissButton = { TextButton(onClick = state::dismiss) { Text(stringResource(R.string.cancel_edit)) } })
    }
}
