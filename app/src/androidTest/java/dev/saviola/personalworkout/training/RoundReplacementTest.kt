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

/** Run the methods separately with a force-stop between them on the round QA build. */
class RoundReplacementTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val app get() = ui.activity.application as WorkoutApplication
    private val training get() = app.training
    private val original = ExerciseDefinition("custom:round-original", "Original timer", "Hold", "", "",
        true, true, false, null)
    private val alternate = original.copy(id = "custom:round-alternate", name = "Alternate reps",
        supportsTime = false, supportsReps = true)
    private val program = WorkoutProgram(ProgramDetails("round-qa", "Two rounds", 300, 2, 0, 0),
        listOf(ProgramEntry("round-entry", original.id, WorkMode.Timed, 15, 2, 0)))
    private fun button(id: Int) = ui.onNodeWithText(ui.activity.getString(id))

    @Test fun replaceFirstRound() {
        assumeTrue(app.packageName.endsWith(".round.testbuild"))
        ui.waitUntil(10_000) { training.ready }
        runBlocking {
            app.workouts.saveExercise(original)
            app.workouts.saveExercise(alternate)
            app.workouts.saveProgram(program)
        }
        ui.runOnIdle { training.start(program, listOf(original, alternate)) }
        ui.waitUntil(10_000) { training.current?.phase == Phase.Preparation }
        button(R.string.player_pause).performClick()
        button(R.string.workout_queue).performScrollTo().performClick()
        ui.onAllNodesWithText(ui.activity.getString(R.string.replace_in_round)).onFirst().performClick()
        ui.onNodeWithText(alternate.name).performClick()
        ui.onNodeWithText("${original.name}: " + ui.activity.getString(R.string.player_seconds, 15)).assertExists()
        ui.onNodeWithText("${alternate.name}: " + ui.activity.getString(R.string.player_target, 10)).assertExists()
        ui.onNode(hasText(ui.activity.getString(R.string.replace_in_round)) and hasClickAction()).performClick()
        ui.waitUntil(5000) { runBlocking { app.workouts.activeWorkout()?.replacements?.size == 1 } }
    }

    @Test fun recoverFinishAndRestartOriginal() {
        assumeTrue(app.packageName.endsWith(".round.testbuild"))
        ui.waitUntil(10_000) { training.recovering }
        val id = checkNotNull(training.sessionId)
        button(R.string.player_resume).performScrollTo().performClick()
        button(R.string.player_skip).performClick()
        repeat(2) { button(R.string.confirm_set).performScrollTo().performClick() }
        repeat(2) { button(R.string.player_skip).performClick() }
        ui.waitUntil(5000) { training.current?.finished == true }
        val saved = runBlocking {
            val steps = checkNotNull(app.workouts.session(id)).steps
            assertEquals(listOf(alternate.id, alternate.id, original.id, original.id), steps.map { it.exerciseId })
            assertEquals(listOf(10, 10, null, null), steps.map { it.actualReps })
            checkNotNull(app.workouts.program(program.details.id))
        }
        assertEquals(program, saved)
        ui.runOnIdle {
            training.close()
            training.start(saved, listOf(original, alternate))
        }
        ui.waitUntil(5000) { training.current?.phase == Phase.Preparation }
        assertEquals(List(4) { original.id }, training.engine!!.plan.sets.map { it.entry.exerciseId })
        ui.runOnIdle { training.dispatch(training.engine!!, training.current!!.revision, PlayerAction.Cancel) }
        ui.waitUntil(5000) { training.current?.finished == true }
    }
}
