package dev.saviola.personalworkout.training

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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

class RepControlsTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun adjustAndConfirmWithKeyboardVisible() {
        assumeTrue(ui.activity.packageName.endsWith(".testbuild"))
        val app = ui.activity.application as WorkoutApplication
        val training = app.training
        val id = UUID.randomUUID().toString()
        val plan = WorkoutProgram(ProgramDetails(id, "Steppers", 0, 1, 0, 0),
            listOf(ProgramEntry("entry", "custom:$id", WorkMode.Repetitions, 1, 1, 0)))
        ui.waitUntil(10_000) { training.ready }
        ui.runOnIdle { training.start(plan, emptyList()) }
        ui.waitUntil(10_000) { training.current?.phase == Phase.RepWork }
        val session = checkNotNull(training.sessionId)
        fun button(label: Int) = ui.onNodeWithContentDescription(ui.activity.getString(label)).performScrollTo()
        fun field(label: Int) = ui.onNodeWithText(ui.activity.getString(label))
        fun text(label: Int) = field(label).fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        button(R.string.decrease_reps).performClick()
        assertEquals("1", text(R.string.actual_reps))
        val plus = button(R.string.increase_reps)
        plus.performTouchInput { repeat(10) { click(center) } }
        assertEquals("11", text(R.string.actual_reps))
        button(R.string.decrease_weight).performClick()
        assertEquals("0", text(R.string.actual_weight))
        field(R.string.actual_weight).performScrollTo().performClick().performTextReplacement("7,5")
        fun keyboardVisible() = ViewCompat.getRootWindowInsets(ui.activity.window.decorView)
            ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        ui.waitUntil(5000) { keyboardVisible() }
        button(R.string.increase_weight).performClick()
        assertEquals("8", text(R.string.actual_weight))
        val confirm = field(R.string.confirm_set).performScrollTo().assertIsDisplayed()
        assertTrue(keyboardVisible())
        confirm.performTouchInput { click() }
        ui.waitUntil(10_000) { training.current?.finished == true }
        val step = runBlocking { checkNotNull(app.workouts.session(session)).steps.single() }
        assertEquals(11, step.actualReps)
        assertEquals(8.0, checkNotNull(step.actualWeightKg), 0.0)
    }
}
