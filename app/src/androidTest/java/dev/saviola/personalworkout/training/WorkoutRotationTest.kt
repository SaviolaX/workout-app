package dev.saviola.personalworkout.training

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.saviola.personalworkout.MainActivity
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.WorkoutApplication
import dev.saviola.personalworkout.domain.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class WorkoutRotationTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun rotate(orientation: Int, expected: Int) {
        ui.activityRule.scenario.onActivity { it.requestedOrientation = orientation }
        ui.waitUntil(10_000) { ui.activity.resources.configuration.orientation == expected }
    }

    @Test fun timerDialogAndResultRetainOneSession() {
        assumeTrue(ui.activity.packageName.endsWith(".testbuild"))
        val app = ui.activity.application as WorkoutApplication
        val training = app.training
        val plan = WorkoutProgram(ProgramDetails("qa:rotation", "Rotation", 0, 1, 0, 0),
            listOf(ProgramEntry("set", "builtin:gentle_march", WorkMode.Timed, 12, 1, 0)))
        val historySize = runBlocking { app.workouts.sessionLog().size }
        ui.waitUntil(10_000) { training.ready }
        ui.runOnIdle { training.start(plan, emptyList()) }
        ui.waitUntil(10_000) { training.current?.phase == Phase.TimedWork }
        val session = requireNotNull(training.sessionId)
        rotate(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, Configuration.ORIENTATION_LANDSCAPE)
        ui.onNodeWithText(ui.activity.getString(R.string.player_pause)).performClick()
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        rotate(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, Configuration.ORIENTATION_PORTRAIT)
        ui.onNodeWithText(ui.activity.getString(R.string.keep_workout)).performClick()
        ui.onNodeWithText(ui.activity.getString(R.string.player_resume)).performClick()
        ui.waitUntil(15_000) { training.engine?.remainingMillis in 1L..1000L }
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.onNode(isDialog()).assertExists()
        ui.waitUntil(5_000) { training.current?.finished == true }
        ui.onNode(isDialog()).assertDoesNotExist()
        rotate(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, Configuration.ORIENTATION_LANDSCAPE)
        ui.onNodeWithText(ui.activity.getString(R.string.summary_sets, 1, 1)).assertExists()
        ui.onNodeWithText(ui.activity.getString(R.string.player_done)).assertIsDisplayed().performClick()
        runBlocking {
            assertNull(app.workouts.activeWorkout())
            assertEquals(historySize + 1, app.workouts.sessionLog().size)
            assertEquals(12_000L, app.workouts.session(session)!!.steps.single().elapsedMillis)
        }
    }
}
