package dev.saviola.personalworkout.training

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.saviola.personalworkout.MainActivity
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.WorkoutApplication
import dev.saviola.personalworkout.domain.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class WorkoutQueueTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun queueSkipsAndRestControlsPersistTheDisplayedSteps() {
        assumeTrue(ui.activity.packageName.endsWith(".testbuild"))
        val app = ui.activity.application as WorkoutApplication
        val training = app.training
        val id = UUID.randomUUID().toString()
        val entry = ProgramEntry("first", "custom:$id", WorkMode.Repetitions, 5, 3, 13)
        val plan = WorkoutProgram(ProgramDetails(id, "Queue", 0, 1, 0, 0),
            listOf(entry, entry.copy(id = "second", sets = 3)))
        ui.waitUntil(10_000) { training.ready }
        ui.runOnIdle { training.start(plan, emptyList()) }
        fun awaitSet(index: Int) = ui.waitUntil(10_000) {
            training.current?.let { it.index == index && it.phase == Phase.RepWork } == true
        }
        fun tap(resource: Int) = ui.onNodeWithText(ui.activity.getString(resource)).performScrollTo().performClick()
        fun dialogTap(resource: Int) = ui.onNode(hasText(ui.activity.getString(resource)) and
            hasAnyAncestor(isDialog()) and hasClickAction()).performClick()
        awaitSet(0)
        val session = checkNotNull(training.sessionId)
        val revision = training.current!!.revision
        tap(R.string.workout_queue)
        ui.onNodeWithText(ui.activity.getString(R.string.queue_current)).assertExists()
        ui.onNodeWithText(ui.activity.getString(R.string.queue_next)).assertExists()
        assertEquals(revision, training.current!!.revision)
        dialogTap(R.string.skip_exercise)
        dialogTap(R.string.keep_workout)
        awaitSet(0)
        tap(R.string.workout_queue)
        dialogTap(R.string.skip_exercise)
        dialogTap(R.string.skip_exercise)
        awaitSet(3)
        tap(R.string.confirm_set)
        ui.waitUntil(5000) { training.current?.phase == Phase.Rest }
        tap(R.string.player_extend_rest)
        tap(R.string.player_shorten_rest)
        tap(R.string.player_shorten_rest)
        awaitSet(4)
        tap(R.string.workout_queue)
        dialogTap(R.string.skip_without_rest)
        awaitSet(5)
        tap(R.string.confirm_set)
        ui.waitUntil(5000) { training.current?.finished == true }
        val steps = runBlocking { checkNotNull(app.workouts.session(session)).steps }
        assertEquals(listOf(null, null, null, 5, null, 5), steps.map { it.actualReps })
        assertEquals(listOf(0L, 0L), steps.slice(1..2).map { it.elapsedMillis })
        assertEquals(listOf("first", "first", "first", "second", "second", "second"), steps.map { it.entryId })
    }
}
