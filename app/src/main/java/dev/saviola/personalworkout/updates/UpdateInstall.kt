package dev.saviola.personalworkout.updates

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

class UpdateFileProvider : FileProvider()

internal enum class InstallStep { Deferred, Obsolete, Permission, Confirm }

internal fun installStep(activeWorkout: Boolean, candidate: Int, installed: Long, permitted: Boolean) = when {
    candidate <= installed -> InstallStep.Obsolete
    activeWorkout -> InstallStep.Deferred
    !permitted -> InstallStep.Permission
    else -> InstallStep.Confirm
}

internal fun permissionIntent(context: Context) = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
    Uri.fromParts("package", context.packageName, null))

@Suppress("DEPRECATION")
internal fun confirmationIntent(context: Context, apk: File): Intent {
    require(apk.parentFile == File(context.cacheDir, "updates") && apk.name.matches(Regex("[0-9a-f]{64}\\.apk")))
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
    return Intent(Intent.ACTION_INSTALL_PACKAGE, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        .putExtra(Intent.EXTRA_RETURN_RESULT, true)
}
