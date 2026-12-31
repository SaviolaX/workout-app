package dev.saviola.personalworkout.training

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.saviola.personalworkout.MainActivity
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.WorkoutApplication
import dev.saviola.personalworkout.domain.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID

/** Invoke separately with a force-stop between methods in the isolated rest-result build. */
class RestResultTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val app get() = ui.activity.application as WorkoutApplication
    private val training get() = app.training
    private fun field(id: Int) = ui.onNodeWithText(ui.activity.getString(id))
    private fun weighted() = ui.onNodeWithText(ui.activity.getString(R.string.confirmed_reps_weight, 7, "0"))

    @Test fun confirmedResultDuringRest() {
        assumeTrue(app.packageName.endsWith(".restresult.testbuild"))
        val id = UUID.randomUUID().toString()
        val program = WorkoutProgram(ProgramDetails(id, "Rest result", 0, 1, 0, 0),
            listOf(ProgramEntry("rep", "custom:$id", WorkMode.Repetitions, 10, 4, 300)))
        ui.waitUntil(10_000) { training.ready }
        ui.runOnIdle { training.start(program, emptyList()) }
        ui.waitUntil(10_000) { training.current?.phase == Phase.RepWork }
        field(R.string.actual_reps).performScrollTo().performTextReplacement("7")
        field(R.string.actual_weight).performScrollTo().performTextReplacement("0")
        field(R.string.confirm_set).performScrollTo().performClick()
        ui.waitUntil(5000) { training.current?.phase == Phase.Rest }
        weighted().assertExists()
    }

    @Test fun reopenedRestShowsOnlyItsOwnConfirmedResult() {
        assumeTrue(app.packageName.endsWith(".restresult.testbuild"))
        ui.waitUntil(10_000) { training.recovering }
        weighted().assertExists()
        val id = checkNotNull(training.sessionId)
        field(R.string.player_resume).performScrollTo().performClick()
        ui.waitUntil(5000) { !training.recovering }
        fun skip() = field(R.string.player_skip).performClick()
        skip()
        weighted().assertDoesNotExist()
        skip()
        ui.waitUntil(5000) { training.current?.phase == Phase.Rest }
        weighted().assertDoesNotExist()
        skip()
        field(R.string.actual_weight).performScrollTo().performTextReplacement("")
        field(R.string.confirm_set).performScrollTo().performClick()
        ui.onNodeWithText(ui.activity.getString(R.string.confirmed_reps_only, 10)).assertExists()
        skip()
        skip()
        ui.waitUntil(5000) { training.current?.finished == true }
        val steps = runBlocking { checkNotNull(app.workouts.session(id)).steps }
        assertEquals(listOf(7, null, 10, null), steps.map { it.actualReps })
        assertEquals(listOf(0.0, null, null, null), steps.map { it.actualWeightKg })
    }
}
