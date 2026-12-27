package dev.saviola.personalworkout

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import dev.saviola.personalworkout.domain.WorkMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import android.view.WindowManager
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class OfflineEditorTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Before fun keepTestActivityVisible() {
        ui.activityRule.scenario.onActivity {
            it.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun label(id: Int) = ui.activity.getString(id)

    private fun waitForText(text: String) {
        ui.waitUntil(10_000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun navigationControl(id: Int): SemanticsNodeInteraction {
        // The persisted app locale can take effect after the Activity starts.
        ui.waitUntil(10_000) { ui.onAllNodesWithContentDescription(label(id)).fetchSemanticsNodes().isNotEmpty() }
        return ui.onNodeWithContentDescription(label(id))
    }

    @Test fun installShowsSubmittedProgramsAndLibrary() {
        waitForText(label(R.string.program_morning_low_impact))
        waitForText(label(R.string.program_dumbbell_home))
        val store = (ui.activity.application as WorkoutApplication).workouts
        val entries = runBlocking { requireNotNull(store.program("template:dumbbell_home")).entries }
        assertEquals(9, entries.size)
        assertEquals(listOf("builtin:supported_dumbbell_row_right", "builtin:supported_dumbbell_row_left"),
            entries.subList(1, 3).map { it.exerciseId })
        navigationControl(R.string.exercises).performClick()
        waitForText(ui.activity.getString(R.string.library_result_count, 17))
        ui.onNodeWithText(label(R.string.create_exercise)).assertIsDisplayed()
    }

    @Test fun installedProgramTitlesFollowAppLanguage() {
        assumeTrue(InstrumentationRegistry.getInstrumentation().targetContext.packageName.endsWith(".testbuild"))
        val settings = (ui.activity.application as WorkoutApplication).appearance
        val original = runBlocking { settings.appearance.first() }
        try {
            for ((language, heading) in listOf(R.string.ukrainian to "Оформлення",
                R.string.english to "Appearance", R.string.ukrainian to "Оформлення")) {
                navigationControl(R.string.settings).performClick()
                ui.onNodeWithText(label(language)).performScrollTo().performClick()
                waitForText(heading)
                navigationControl(R.string.programs).performClick()
                waitForText(label(R.string.program_morning_low_impact))
                waitForText(label(R.string.program_dumbbell_home))
            }
        } finally {
            runBlocking { settings.setLanguage(original.language) }
        }
    }

    @Test fun languageAndThemeSurviveRecreation() {
        assumeTrue(InstrumentationRegistry.getInstrumentation().targetContext.packageName.endsWith(".testbuild"))
        val settings = (ui.activity.application as WorkoutApplication).appearance
        val original = runBlocking { settings.appearance.first() }
        try {
            navigationControl(R.string.settings).performClick()
            for (theme in listOf(R.string.light, R.string.system_theme, R.string.dark)) {
                val control = ui.onNodeWithText(label(theme)).performScrollTo()
                control.performClick()
                val selected = hasText(label(theme)) and isSelected()
                ui.waitUntil(10_000) { ui.onAllNodes(selected).fetchSemanticsNodes().isNotEmpty() }
            }
            ui.onNodeWithText(label(R.string.english)).performScrollTo().performClick()
            waitForText("Appearance")
            ui.onNodeWithText("Ukrainian").performScrollTo().performClick()
            waitForText("Оформлення")
            ui.activityRule.scenario.recreate()
            waitForText("Оформлення")
            ui.onNodeWithText("Темна").performScrollTo().assertIsSelected()
            ui.onNodeWithText("Українська").performScrollTo().assertIsSelected()
        } finally {
            runBlocking {
                settings.setTheme(original.theme)
                settings.setLanguage(original.language)
            }
        }
    }
    private fun addTestExercises() = runBlocking {
        val store = (ui.activity.application as WorkoutApplication).workouts
        for (key in listOf("squat", "plank")) {
            store.saveExercise(dev.saviola.personalworkout.domain.ExerciseDefinition("custom:qa-$key", "QA $key",
                "Test instructions", "strength", "bodyweight", key == "plank", true, key != "plank", null))
        }
    }

    private fun editorControl(id: Int): SemanticsNodeInteraction {
        val matcher = hasText(label(id))
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(matcher)
        return ui.onNode(matcher).performScrollTo()
    }

    @Test fun cancelRemainsVisibleInALongDraft() {
        assumeTrue(InstrumentationRegistry.getInstrumentation().targetContext.packageName.endsWith(".testbuild"))
        addTestExercises()
        navigationControl(R.string.create_program).performClick()
        repeat(4) {
            ui.onNodeWithText(label(R.string.add_exercise)).performClick()
            ui.onNodeWithText("QA plank").performScrollTo().performClick()
        }
        ui.onNode(hasScrollToIndexAction()).performScrollToIndex(3)
        ui.onNodeWithText(label(R.string.program_name)).assertIsNotDisplayed()
        ui.onNodeWithText(label(R.string.cancel_edit)).assertIsDisplayed().performClick()
        ui.onNodeWithText(label(R.string.save_program)).assertDoesNotExist()
        navigationControl(R.string.create_program).performClick()
        editorControl(R.string.empty_draft).assertIsDisplayed()
    }

    @Test fun saveReorderAndReopenMixedProgram() {
        assumeTrue(InstrumentationRegistry.getInstrumentation().targetContext.packageName.endsWith(".testbuild"))
        addTestExercises()
        val store = (ui.activity.application as WorkoutApplication).workouts
        val name = "QA-${UUID.randomUUID()}"
        navigationControl(R.string.create_program).performClick()
        editorControl(R.string.program_name).performTextReplacement(name)
        ui.onNodeWithText(label(R.string.add_exercise)).assertIsDisplayed().performClick()
        ui.onNodeWithText("QA squat").performScrollTo().performClick()
        editorControl(R.string.reps).performClick()
        editorControl(R.string.rep_target).performTextReplacement("17")
        ui.onNodeWithText(label(R.string.add_exercise)).assertIsDisplayed().performClick()
        ui.onNodeWithText("QA plank").performScrollTo().performClick()
        val up = hasText(label(R.string.move_up)) and isEnabled()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(up)
        ui.onNode(up).performScrollTo().performClick()
        ui.onNodeWithText(label(R.string.save_program)).assertIsDisplayed().performClick()
        ui.waitUntil(10_000) { ui.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty() }
        try {
            ui.activityRule.scenario.recreate()
            ui.waitUntil(10_000) { ui.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithContentDescription(ui.activity.getString(R.string.program_actions, name)).performClick()
            ui.onNodeWithText(label(R.string.edit_item)).performClick()
            editorControl(R.string.rep_target)
            ui.onNodeWithText("17").assertIsDisplayed()
            runBlocking {
                val program = store.program(store.programs().single { it.name == name }.id)!!
                assertEquals(listOf("custom:qa-plank", "custom:qa-squat"), program.entries.map { it.exerciseId })
                assertEquals(17, program.entries.last().target)
                assertEquals(listOf(WorkMode.Timed, WorkMode.Repetitions), program.entries.map { it.mode })
            }
        } finally {
            runBlocking { store.programs().singleOrNull { it.name == name }?.let { store.deleteProgram(it.id) } }
        }
    }
}
