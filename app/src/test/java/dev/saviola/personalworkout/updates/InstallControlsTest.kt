package dev.saviola.personalworkout.updates

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import android.content.pm.ActivityInfo
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.saviola.personalworkout.WorkoutApplication
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class InstallTestApplication : WorkoutApplication() {
    override fun onCreate() {
        super.onCreate()
        shadowOf(packageManager).addOrUpdateActivity(ActivityInfo().also {
            it.name = ComponentActivity::class.java.name
            it.packageName = packageName
            it.applicationInfo = applicationInfo
        })
    }
    internal val release = Release("1.0.0", 100, "Fixture", "", 3,
        "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
    override val updateChecks by lazy { UpdateChecks(this, 1, { release }) }
    override val apkDownload by lazy {
        val installed = ApkIdentity(packageName, 1, setOf("fixture"))
        ApkDownload(File(cacheDir, "updates"), { installed }, { installed.copy(code = 100) },
            { _, consume -> consume("abc".byteInputStream(), 3) })
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "en", application = InstallTestApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InstallControlsTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    private fun click(text: String) {
        ui.waitUntil(10_000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(text).performClick()
    }

    private fun finish(action: String, granted: Boolean) {
        val activity = shadowOf(ui.activity)
        ui.waitUntil(10_000) { activity.peekNextStartedActivityForResult() != null }
        ui.runOnIdle {
            val request = activity.nextStartedActivityForResult
            assertEquals(action, request.intent.action)
            shadowOf(ui.activity.packageManager).setCanRequestPackageInstalls(granted)
            activity.callOnActivityResult(request.requestCode, Activity.RESULT_CANCELED, Intent())
        }
    }

    @Suppress("DEPRECATION")
    @Test fun denialAndInstallerCancellationBothAllowExplicitRetry() {
        val app = ui.activity.application as InstallTestApplication
        ui.setContent { InstallControls(app.release, activeWorkout = false) }
        click("Download update")
        click("Install update")
        finish(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, false)
        ui.onNodeWithText("Installation permission was denied. Tap Install update to try again.").assertExists()
        click("Install update")
        finish(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, true)
        click("Install update")
        finish(Intent.ACTION_INSTALL_PACKAGE, true)
        ui.onNodeWithText("Installation did not finish. You can try again.").assertExists()
        click("Install update")
        finish(Intent.ACTION_INSTALL_PACKAGE, true)
    }
}
