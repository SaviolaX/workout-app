package dev.saviola.personalworkout.training

import androidx.compose.ui.semantics.SemanticsProperties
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

/** Run each method separately in order, force-stopping the QA package between them. */
class WeightMemoryTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val app get() = ui.activity.application as WorkoutApplication
    private val training get() = app.training
    private fun label(id: Int) = ui.activity.getString(id)
    private fun weight() = ui.onNodeWithText(label(R.string.actual_weight))
    private fun checkWeight(expected: String) {
        assertEquals(expected, weight().fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
    }
    private fun confirm() = ui.onNodeWithText(label(R.string.confirm_set)).performScrollTo().performClick()
    private fun awaitSet(index: Int) = ui.waitUntil(10_000) {
        training.current?.let { !it.finished && it.index == index && it.phase == Phase.RepWork } == true
    }

    @Test fun enterTwoWeightsAndReturnToFirstExercise() {
        assumeTrue(app.packageName.endsWith(".weight.testbuild"))
        val id = UUID.randomUUID().toString()
        val a = ProgramEntry("a", "custom:$id-a", WorkMode.Repetitions, 12, 1, 0)
        val b = a.copy(id = "b", exerciseId = "custom:$id-b")
        val details = ProgramDetails(id, "Weight memory", 0, 1, 0, 0)
        val plan = WorkoutProgram(details, listOf(a, b, a.copy(id = "again")))
        val historical = PerformedStep(a.id, a.exerciseId, "Same name", 1, 1, a.mode, a.target,
            StepStatus.Completed, 100, 7, 0.0)
        runBlocking {
            app.workouts.recordSession(SessionRecord(SessionDetails("old:$id", id, details.name, 0, 100,
                "1970-01-01", "UTC", SessionStatus.Completed), listOf(historical)))
        }
        ui.waitUntil(10_000) { training.ready }
        ui.runOnIdle { training.start(plan, listOf(a, b).map {
            ExerciseDefinition(it.exerciseId, "Same name", "Cue", "strength", "dumbbell", false, false, true, null)
        }) }
        awaitSet(0)
        checkWeight("0")
        ui.onNodeWithText(ui.activity.getString(R.string.previous_set_weight, 7, "0")).assertExists()
        weight().performScrollTo().performTextReplacement("8")
        confirm()
        awaitSet(1)
        checkWeight("")
        weight().performScrollTo().performTextReplacement("5")
        confirm()
        awaitSet(2)
        checkWeight("8")
    }

    @Test fun recoverClearRecreateAndStartDifferentProgram() {
        assumeTrue(app.packageName.endsWith(".weight.testbuild"))
        ui.waitUntil(10_000) { training.recovering }
        val id = checkNotNull(training.sessionId)
        ui.onNodeWithText(label(R.string.player_resume)).performScrollTo().performClick()
        awaitSet(2)
        checkWeight("8")
        weight().performScrollTo().performTextReplacement("")
        ui.activityRule.scenario.recreate()
        checkWeight("")
        confirm()
        ui.waitUntil(10_000) { training.current?.finished == true }
        val saved = runBlocking { checkNotNull(app.workouts.session(id)) }
        assertEquals(listOf(8.0, 5.0, null), saved.steps.map { it.actualWeightKg })
        val program = WorkoutProgram(ProgramDetails("next:$id", "Different program", 0, 1, 0, 0),
            listOf(ProgramEntry("new", saved.steps.first().exerciseId, WorkMode.Repetitions, 9, 1, 0)))
        ui.onNodeWithText(label(R.string.player_done)).performClick()
        ui.runOnIdle { training.start(program, emptyList()) }
        awaitSet(0)
        checkWeight("8")
        ui.onNodeWithText(ui.activity.getString(R.string.latest_set_weight, 12, "8")).assertExists()
        ui.onNodeWithText(label(R.string.player_skip)).performClick()
        ui.waitUntil(10_000) { training.current?.finished == true }
        assertNull(training.finalSteps.single().actualWeightKg)
    }
}
