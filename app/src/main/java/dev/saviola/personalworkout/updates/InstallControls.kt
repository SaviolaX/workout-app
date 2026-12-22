package dev.saviola.personalworkout.updates

import android.app.Activity
import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.saviola.personalworkout.BuildConfig
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.WorkoutApplication
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun InstallControls(release: Release, activeWorkout: Boolean) = key(release) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var verified by rememberSaveable(release.sha256) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by rememberSaveable { mutableIntStateOf(0) }
    val activityResult = remember { ActivityResultContracts.StartActivityForResult() }
    val confirm = rememberLauncherForActivityResult(activityResult) {
        busy = false
        if (it.resultCode != Activity.RESULT_OK) {
            message = R.string.install_incomplete
        }
    }
    val permission = rememberLauncherForActivityResult(activityResult) {
        busy = false
        message = if (context.packageManager.canRequestPackageInstalls()) 0 else R.string.install_denied
    }
    if (!verified) {
        DownloadControls(release) {
            verified = true
            message = 0
        }
    } else Button(enabled = !busy, onClick = {
        busy = true
        message = 0
        scope.launch {
            val file = File(context.cacheDir, "updates/${release.sha256}.apk")
            if (!withContext(Dispatchers.IO) { file.isFile }) {
                verified = false
                message = R.string.download_failed
                busy = false
                return@launch
            }
            try {
                when (installStep(activeWorkout, release.code, BuildConfig.VERSION_CODE.toLong(),
                    context.packageManager.canRequestPackageInstalls())) {
                    InstallStep.Permission -> permission.launch(permissionIntent(context))
                    InstallStep.Confirm -> confirm.launch(confirmationIntent(context, file))
                    InstallStep.Deferred -> { message = R.string.install_deferred; busy = false }
                    InstallStep.Obsolete -> { message = R.string.no_update; busy = false }
                }
            } catch (_: ActivityNotFoundException) {
                message = R.string.install_incomplete
                busy = false
            } catch (_: SecurityException) {
                message = R.string.install_denied
                busy = false
            }
        }
    }) { Text(stringResource(R.string.install_update)) }
    if (message != 0) Text(stringResource(message))
}

@Composable
private fun DownloadControls(release: Release, onVerified: () -> Unit) {
    val application = LocalContext.current.applicationContext as WorkoutApplication
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    var percent by remember { mutableIntStateOf(0) }
    var cancelling by remember { mutableStateOf(false) }
    var message by rememberSaveable { mutableIntStateOf(0) }
    if (job != null) {
        LinearProgressIndicator(progress = { percent / 100f })
        Text(when {
            cancelling -> stringResource(R.string.cancelling_download)
            percent == 100 -> stringResource(R.string.verifying_update)
            else -> stringResource(R.string.download_progress, percent)
        })
        Button(enabled = !cancelling, onClick = {
            cancelling = true
            job?.cancel()
        }) { Text(stringResource(R.string.cancel_download)) }
    } else {
        Button(onClick = {
            if (job != null) return@Button
            message = 0
            percent = 0
            cancelling = false
            val download = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    application.apkDownload.download(release) { bytes ->
                        percent = (100 * bytes / release.size).toInt()
                    }
                    onVerified()
                } catch (cancelled: CancellationException) {
                    message = R.string.download_cancelled
                    throw cancelled
                } catch (_: IOException) {
                    message = R.string.download_failed
                } finally {
                    job = null
                }
            }
            // An immediate failure can clear job before launch returns. Publish the handle first.
            job = download
            download.start()
        }) { Text(stringResource(if (message == 0) R.string.download_update else R.string.retry_download)) }
        if (message != 0) Text(stringResource(message))
    }
}
