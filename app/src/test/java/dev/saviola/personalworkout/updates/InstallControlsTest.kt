package dev.saviola.personalworkout.updates

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import android.content.pm.ActivityInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.saviola.personalworkout.WorkoutApplication
import dev.saviola.personalworkout.BuildConfig
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.designsystem.WorkoutTheme
import dev.saviola.personalworkout.domain.ThemeMode
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CountDownLatch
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
    internal var openBody: () -> InputStream = { "abc".byteInputStream() }
    internal var downloadDispatcher: kotlinx.coroutines.CoroutineDispatcher = kotlinx.coroutines.Dispatchers.IO
    override val apkDownload by lazy {
        val installed = ApkIdentity(packageName, 1, setOf("fixture"))
        ApkDownload(File(cacheDir, "updates"), { installed }, { installed.copy(code = 100) },
            { _, consume -> openBody().use { consume(it, 3) } }, downloadDispatcher)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "en", application = InstallTestApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InstallControlsTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    private fun click(text: String) {
        waitFor(text)
        ui.onNodeWithText(text).performClick()
    }

    private fun waitFor(text: String) =
        ui.waitUntil("Text appears: $text", 10_000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test fun downloadControlsInEnglish() = exerciseDownloadControls()

    @Test fun immediateFailureLeavesRetryAvailable() {
        val app = ui.activity.application as InstallTestApplication
        app.downloadDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
        app.openBody = { throw IOException("offline fixture") }
        ui.setContent { InstallControls(app.release, activeWorkout = false) }
        click(app.getString(R.string.download_update))
        waitFor(app.getString(R.string.download_failed))
        app.openBody = { "abc".byteInputStream() }
        click(app.getString(R.string.retry_download))
        waitFor(app.getString(R.string.install_update))
    }

    @Test @Config(qualifiers = "uk-night")
    fun downloadControlsInUkrainian() = exerciseDownloadControls()

    private fun exerciseDownloadControls() {
        val app = ui.activity.application as InstallTestApplication
        val mode = mutableStateOf(ThemeMode.System)
        val status = mutableStateOf(CheckStatus.Current)
        val allowRead = CountDownLatch(1)
        app.openBody = {
            object : ByteArrayInputStream("abc".toByteArray()) {
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    if (pos == 0) return super.read(buffer, offset, 1)
                    allowRead.await()
                    return super.read(buffer, offset, length)
                }
            }
        }
        ui.setContent {
            val dark = when (mode.value) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Dark -> true
                ThemeMode.Light -> false
            }
            WorkoutTheme(dark) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    UpdateControls(CheckState(status = status.value, release = app.release), {}, { _, _ -> })
                }
            }
        }
        for (theme in ThemeMode.entries) {
            ui.runOnIdle { mode.value = theme }
            waitFor(app.getString(R.string.installed_version, BuildConfig.VERSION_NAME))
            waitFor(app.getString(R.string.latest_version, app.release.version))
            waitFor(app.release.notes)
        }
        ui.runOnIdle { status.value = CheckStatus.Available }
        fun clickDownloadControl(id: Int) {
            val label = ui.activity.getString(id)
            waitFor(label)
            ui.onNodeWithText(label).performScrollTo().performClick()
        }
        try {
            clickDownloadControl(R.string.download_update)
            waitFor(app.getString(R.string.download_progress, 33))
            clickDownloadControl(R.string.cancel_download)
            waitFor(app.getString(R.string.cancelling_download))
        } finally {
            allowRead.countDown()
        }
        waitFor(app.getString(R.string.download_cancelled))
        app.openBody = { throw IOException("offline fixture") }
        clickDownloadControl(R.string.retry_download)
        waitFor(app.getString(R.string.download_failed))
        app.openBody = { "abc".byteInputStream() }
        clickDownloadControl(R.string.retry_download)
        waitFor(app.getString(R.string.install_update))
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
