package dev.saviola.personalworkout.updates

import android.app.Activity
import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Button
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun InstallControls(release: Release, activeWorkout: Boolean) = key(release) {
    val context = LocalContext.current
    val application = context.applicationContext as WorkoutApplication
    val scope = rememberCoroutineScope()
    var verified by rememberSaveable(release.sha256) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by rememberSaveable { mutableIntStateOf(0) }
    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        busy = false
        if (it.resultCode != Activity.RESULT_OK) {
            message = R.string.install_incomplete
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        busy = false
        message = if (context.packageManager.canRequestPackageInstalls()) 0 else R.string.install_denied
    }
    Button(enabled = !busy, onClick = {
        busy = true
        message = 0
        if (!verified) {
            scope.launch {
                try {
                    application.apkDownload.download(release)
                    verified = true
                } catch (_: IOException) {
                    message = R.string.download_failed
                } finally {
                    busy = false
                }
            }
        } else scope.launch {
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
    }) { Text(stringResource(if (!verified) R.string.download_update else R.string.install_update)) }
    if (message != 0) Text(stringResource(message))
}
