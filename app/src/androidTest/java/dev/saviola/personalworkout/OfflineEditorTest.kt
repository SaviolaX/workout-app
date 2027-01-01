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
import org.junit.Assert.assertTrue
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

    private fun scrollToProgram(name: String) {
        ui.waitUntil(10_000) { ui.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().size == 1 }
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(name))
    }

    private fun navigationControl(id: Int): SemanticsNodeInteraction {
        // The persisted app locale can take effect after the Activity starts.
        ui.waitUntil(10_000) { ui.onAllNodesWithContentDescription(label(id)).fetchSemanticsNodes().isNotEmpty() }
        return ui.onNodeWithContentDescription(label(id))
    }

    @Test fun installShowsSubmittedProgramsAndLibrary() {
        navigationControl(R.string.programs).performClick()
        ui.waitUntil(10_000) { ui.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().size == 1 }
        for (program in listOf(R.string.program_morning_low_impact, R.string.program_dumbbell_home)) {
            ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label(program)))
            ui.onNodeWithText(label(program)).assertIsDisplayed()
        }
        val store = (ui.activity.application as WorkoutApplication).workouts
        val entries = runBlocking { requireNotNull(store.program("template:dumbbell_home")).entries }
        assertEquals(9, entries.size)
        assertEquals(listOf("builtin:supported_dumbbell_row_right", "builtin:supported_dumbbell_row_left"),
            entries.subList(1, 3).map { it.exerciseId })
        navigationControl(R.string.exercises).performClick()
        val available = runBlocking { store.exercises().filterNot { it.archived } }
        assertEquals(17, available.count { it.id.startsWith("builtin:") })
        waitForText(ui.activity.getString(R.string.library_result_count, available.size))
        ui.onNodeWithText(label(R.string.create_exercise)).assertIsDisplayed()
    }

    /** Capture the populated screens at the device's current font scale for visual acceptance. */
    @Test fun reviewPopulatedWorkoutScreens() {
        assumeTrue(InstrumentationRegistry.getInstrumentation().targetContext.packageName.endsWith(".testbuild"))
        fun capture(screen: String) {
            ui.waitForIdle()
            val shot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            try {
                java.io.File(ui.activity.cacheDir, "review-$screen.png").outputStream().use {
                    check(shot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally {
                shot.recycle()
            }
        }
        val title = label(R.string.program_morning_low_impact)
        navigationControl(R.string.programs).performClick()
        scrollToProgram(title)
        capture("programs")
        navigationControl(R.string.exercises).performClick()
        val store = (ui.activity.application as WorkoutApplication).workouts
        val exerciseCount = runBlocking { store.exercises().count { !it.archived } }
        waitForText(ui.activity.getString(R.string.library_result_count, exerciseCount))
        capture("library")
        navigationControl(R.string.programs).performClick()
        scrollToProgram(title)
        val details = hasText(label(R.string.program_details)) and hasAnyAncestor(hasTestTag("template:morning_low_impact"))
        fun tapControl(control: SemanticsNodeInteraction) {
            control.performScrollTo().assertIsDisplayed()
            val target = control.fetchSemanticsNode().touchBoundsInRoot
            val minimum = 48 * ui.activity.resources.displayMetrics.density
            assertTrue("Touch target smaller than 48 dp: $target", target.width >= minimum && target.height >= minimum)
            control.performTouchInput { click() }
        }
        tapControl(ui.onNode(details))
        waitForText(label(R.string.edit_item))
        capture("program-details")
        ui.onNode(hasText(label(R.string.player_start)) and hasAnyAncestor(isDialog())).assertIsDisplayed().performClick()
        waitForText(label(R.string.player_prepare))
        ui.onNodeWithText(label(R.string.player_skip)).assertIsDisplayed().performClick()
        waitForText(label(R.string.gentle_march))
        capture("work")
        ui.onNodeWithText(label(R.string.player_skip)).assertIsDisplayed().performClick()
        val extend = ui.onNodeWithText(label(R.string.player_extend_rest))
        tapControl(extend)
        val training = (ui.activity.application as WorkoutApplication).training
        ui.waitUntil(5_000) { training.current?.extendedRestMillis == 35_000L }
        capture("rest")
        ui.onNodeWithText(label(R.string.player_stop)).performScrollTo().performClick()
        ui.onNode(hasText(label(R.string.player_stop)) and hasAnyAncestor(isDialog())).performClick()
        waitForText(label(R.string.player_done))
        ui.onNodeWithText(label(R.string.player_done)).performClick()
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

    @Test fun launchSubmittedProgramsOffline() {
        assumeTrue(InstrumentationRegistry.getInstrumentation().targetContext.packageName.endsWith(".testbuild"))
        val resolver = ui.activity.contentResolver
        assertEquals(1, android.provider.Settings.Global.getInt(resolver, "airplane_mode_on"))
        assertEquals(0, android.provider.Settings.Global.getInt(resolver, "wifi_on"))
        for ((id, title, first) in listOf(
            Triple("template:morning_low_impact", R.string.program_morning_low_impact, R.string.gentle_march),
            Triple("template:dumbbell_home", R.string.program_dumbbell_home, R.string.dumbbell_biceps_curl))) {
            val name = label(title)
            navigationControl(R.string.programs).performClick()
            waitForText(name)
            val start = hasText(label(R.string.player_start)) and hasAnyAncestor(hasTestTag(id))
            ui.onNode(start).performScrollTo().performClick()
            val firstName = label(first)
            ui.waitUntil(20_000) { ui.onAllNodesWithText(firstName).fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText(label(R.string.player_pause)).performClick()
            ui.onNode(hasScrollAction()).performTouchInput { swipeUp() }
            val shot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            val file = java.io.File(ui.activity.cacheDir, "player-${ui.activity.resources.getResourceEntryName(first)}.png")
            file.outputStream().use { check(shot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) }
            shot.recycle()
            ui.onNodeWithText(label(R.string.player_stop)).performScrollTo().performClick()
            ui.onNode(hasText(label(R.string.player_stop)) and hasAnyAncestor(isDialog())).performClick()
            waitForText(label(R.string.player_done))
            ui.onNodeWithText(label(R.string.player_done)).performClick()
        }
    }

    @Test fun personalReplacementInSubmittedProgramIsIsolated() {
        assumeTrue(InstrumentationRegistry.getInstrumentation().targetContext.packageName.endsWith(".testbuild"))
        val store = (ui.activity.application as WorkoutApplication).workouts
        val title = label(R.string.program_morning_low_impact)
        navigationControl(R.string.programs).performClick()
        waitForText(title)
        val morning = runBlocking { requireNotNull(store.program("template:morning_low_impact")) }
        val dumbbell = runBlocking { requireNotNull(store.program("template:dumbbell_home")) }
        val movement = dev.saviola.personalworkout.domain.ExerciseDefinition(
            "custom:${UUID.randomUUID()}", "CAT.3 movement", "QA", "strength", "bodyweight", false, true, false, null)
        val name = "CAT.3 ${UUID.randomUUID()}"
        runBlocking { store.saveExercise(movement) }
        try {
            // Reopen Programs to load the new personal exercise into the picker.
            navigationControl(R.string.exercises).performClick()
            navigationControl(R.string.programs).performClick()
            waitForText(title)
            ui.onNodeWithContentDescription(ui.activity.getString(R.string.program_actions, title)).performClick()
            ui.onNodeWithText(label(R.string.duplicate_program_item)).performClick()
            editorControl(R.string.program_name).performTextReplacement(name)
            expandEntry(1, label(R.string.gentle_march))
            val replace = hasText(label(R.string.replace_exercise))
            ui.onNode(hasScrollToIndexAction()).performScrollToNode(replace)
            ui.onAllNodes(replace).onFirst().performScrollTo().performClick()
            ui.onNodeWithText(movement.name).performScrollTo().performClick()
            ui.onNodeWithText(label(R.string.save_program)).performClick()
            waitForText(name)
            runBlocking {
                val copy = requireNotNull(store.program(store.programs().single { it.name == name }.id))
                assertEquals(listOf(movement.id) + morning.entries.drop(1).map { it.exerciseId },
                    copy.entries.map { it.exerciseId })
                assertEquals(morning, store.program(morning.details.id))
                assertEquals(dumbbell, store.program(dumbbell.details.id))
            }
        } finally {
            runBlocking {
                store.programs().singleOrNull { it.name == name }?.let { store.deleteProgram(it.id) }
                store.saveExercise(movement.copy(archived = true))
            }
        }
    }

    @Test fun allProgramsShowsListWhileTabResumesRotatedDraft() {
        assumeTrue(InstrumentationRegistry.getInstrumentation().targetContext.packageName.endsWith(".testbuild"))
        navigationControl(R.string.programs).performClick()
        ui.onNodeWithText(label(R.string.new_program)).performClick()
        val name = "Unsaved QA draft"
        editorControl(R.string.program_name).performTextReplacement(name)
        navigationControl(R.string.home).performClick()
        ui.onNodeWithText(label(R.string.all_programs)).performScrollTo().performClick()
        ui.onNodeWithText(label(R.string.new_program)).assertExists()
        ui.onNodeWithText(label(R.string.save_program)).assertDoesNotExist()
        navigationControl(R.string.settings).performClick()
        navigationControl(R.string.programs).performClick()
        waitForText(name)
        val original = ui.activity.requestedOrientation
        try {
            ui.activityRule.scenario.onActivity {
                it.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
            ui.waitUntil(10_000) {
                ui.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            }
            waitForText(name)
        } finally {
            ui.activityRule.scenario.onActivity { it.requestedOrientation = original }
        }
    }

    @Test fun cancelRemainsVisibleInALongDraft() {
        assumeTrue(InstrumentationRegistry.getInstrumentation().targetContext.packageName.endsWith(".testbuild"))
        addTestExercises()
        navigationControl(R.string.programs).performClick()
        ui.onNodeWithText(label(R.string.new_program)).performClick()
        repeat(4) {
            ui.onNodeWithText(label(R.string.add_exercise)).performClick()
            ui.onNode(hasScrollToIndexAction() and hasAnyAncestor(isDialog())).performScrollToNode(hasText("QA plank"))
            ui.onNodeWithText("QA plank").performScrollTo().performClick()
        }
        ui.onNode(hasScrollToIndexAction()).performScrollToIndex(3)
        ui.onNodeWithText(label(R.string.program_name)).assertIsNotDisplayed()
        ui.onNodeWithText(label(R.string.cancel_edit)).assertIsDisplayed().performClick()
        ui.onNodeWithText(label(R.string.continue_editing)).performClick()
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.onNodeWithText(label(R.string.discard_draft)).performClick()
        ui.onNodeWithText(label(R.string.save_program)).assertDoesNotExist()
        ui.onNodeWithText(label(R.string.new_program)).performClick()
        editorControl(R.string.empty_draft).assertIsDisplayed()
    }

    private fun expandEntry(index: Int, name: String) {
        val title = ui.activity.getString(R.string.editor_entry_title, index, name)
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(title))
        ui.onNodeWithText(title).performScrollTo().performClick()
    }

    @Test fun saveReorderAndReopenMixedProgram() {
        assumeTrue(InstrumentationRegistry.getInstrumentation().targetContext.packageName.endsWith(".testbuild"))
        addTestExercises()
        val store = (ui.activity.application as WorkoutApplication).workouts
        val name = "QA-${UUID.randomUUID()}"
        navigationControl(R.string.programs).performClick()
        ui.onNodeWithText(label(R.string.new_program)).performClick()
        editorControl(R.string.program_name).performTextReplacement(name)
        ui.onNodeWithText(label(R.string.add_exercise)).assertIsDisplayed().performClick()
        ui.onNode(hasScrollToIndexAction() and hasAnyAncestor(isDialog())).performScrollToNode(hasText("QA squat"))
        ui.onNodeWithText("QA squat").performScrollTo().performClick()
        expandEntry(1, "QA squat")
        editorControl(R.string.reps).performClick()
        editorControl(R.string.rep_target).performTextReplacement("17")
        ui.onNodeWithText(label(R.string.add_exercise)).assertIsDisplayed().performClick()
        ui.onNode(hasScrollToIndexAction() and hasAnyAncestor(isDialog())).performScrollToNode(hasText("QA plank"))
        ui.onNodeWithText("QA plank").performScrollTo().performClick()
        expandEntry(2, "QA plank")
        val up = hasText(label(R.string.move_up)) and isEnabled()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(up)
        ui.onNode(up).performScrollTo().performClick()
        ui.onNodeWithText(label(R.string.save_program)).assertIsDisplayed().performClick()
        try {
            waitForText(label(R.string.new_program))
            scrollToProgram(name)
            ui.activityRule.scenario.recreate()
            scrollToProgram(name)
            ui.onNodeWithContentDescription(ui.activity.getString(R.string.program_actions, name)).performScrollTo().performClick()
            ui.onNodeWithText(label(R.string.edit_item)).performClick()
            waitForText(label(R.string.program_name))
            expandEntry(2, "QA squat")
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
