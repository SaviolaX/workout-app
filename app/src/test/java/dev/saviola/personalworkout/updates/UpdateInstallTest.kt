package dev.saviola.personalworkout.updates

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class UpdateInstallTest {
    @Test fun retryAlwaysRechecksVersionPermissionAndWorkout() {
        assertEquals(InstallStep.Permission, installStep(false, 2, 1, false))
        assertEquals(InstallStep.Deferred, installStep(true, 2, 1, true))
        assertEquals(InstallStep.Confirm, installStep(false, 2, 1, true))
        for (installed in 2L..3L) assertEquals(InstallStep.Obsolete, installStep(false, 2, installed, true))
    }

    @Suppress("DEPRECATION")
    @Test fun systemConfirmationCanReadOnlyTheSelectedPrivateApk() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val permission = permissionIntent(context)
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, permission.action)
        assertEquals("package:${context.packageName}", permission.dataString)
        val file = File(context.cacheDir, "updates/${"ab".repeat(32)}.apk")
        file.parentFile!!.mkdirs()
        file.writeText("fixture")
        val intent = confirmationIntent(context, file)
        assertEquals(Intent.ACTION_INSTALL_PACKAGE, intent.action)
        assertEquals("content", intent.data!!.scheme)
        assertEquals("${context.packageName}.updates", intent.data!!.authority)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, intent.flags)
        assertTrue(intent.getBooleanExtra(Intent.EXTRA_RETURN_RESULT, false))
        assertEquals("fixture", context.contentResolver.openInputStream(intent.data!!)!!.bufferedReader().use { it.readText() })
        assertThrows(IllegalArgumentException::class.java) { confirmationIntent(context, File(context.cacheDir, "updates/pending.apk")) }
    }
}
