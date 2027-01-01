package dev.saviola.personalworkout

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onAllNodesWithText
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ActivityScenario
import dev.saviola.personalworkout.domain.*
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "en", application = OfflineApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NavigationTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test
    fun opensEachDestinationAndReturnsToProgramsOnBack() {
        waitFor("No saved programs yet.")
        ui.onNodeWithText("No saved programs yet.").assertIsDisplayed()
        for ((tab, content) in listOf(
            "Exercises" to "Search exercises",
            "Statistics" to "History",
            "Settings" to "Appearance",
        )) {
            tapNavigation(tab)
            waitFor(content)
            ui.onNodeWithText(content).assertIsDisplayed()
        }
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        waitFor("No saved programs yet.")
        ui.onNodeWithText("No saved programs yet.").assertIsDisplayed()
    }

    @Test
    fun ukrainianAndDarkModeAreRestoredOnRecreation() {
        tapNavigation("Settings")
        ui.onNodeWithText("Dark").performClick()
        ui.onNodeWithText("Ukrainian").performScrollTo().performClick()
        waitFor("Оформлення")
        ui.activityRule.scenario.recreate()
        waitFor("Оформлення")
        ui.onNodeWithText("Темна").assertIsSelected()
        ui.onNodeWithText("Українська").assertIsSelected()
        ui.activityRule.scenario.close()
        // Drop the pre-33 in-memory locale, then launch without saved Activity state.
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
        ActivityScenario.launch(MainActivity::class.java).use {
            tapNavigation("Налаштування")
            ui.onNodeWithText("Темна").assertIsSelected()
            ui.onNodeWithText("Українська").assertIsSelected()
        }
    }

    private fun scrollHistoryTo(text: String) {
        ui.waitUntil(10_000) { ui.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().size == 1 }
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text))
        ui.onNodeWithText(text).performScrollTo().assertIsDisplayed()
    }

    private fun tapNavigation(description: String) {
        ui.waitUntil(10_000) { ui.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithContentDescription(description).assertIsDisplayed().performClick()
    }

    private fun waitFor(text: String) {
        ui.waitUntil(10_000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun newProgram() {
        tapNavigation(ui.activity.getString(R.string.programs))
        val label = ui.activity.getString(R.string.new_program)
        waitFor(label)
        ui.onNodeWithText(label).performScrollTo().performClick()
    }

    @Test fun programsTabResumesDraftAndAllProgramsOpensList() {
        waitFor("All programs")
        newProgram()
        waitFor("Program name")
        ui.onNodeWithText("Program name").performTextInput("Unfinished")
        tapNavigation("Home")
        ui.onNodeWithText("All programs").performScrollTo().performClick()
        waitFor("No saved programs yet.")
        tapNavigation("Settings")
        tapNavigation("Programs")
        waitFor("Unfinished")
        ui.activityRule.scenario.recreate()
        waitFor("Unfinished")
    }

    @Test fun blankProgramNameShowsAnInlineErrorUntilCorrected() {
        newProgram()
        waitFor("Program name")
        val name = ui.onNodeWithText("Program name")
        val message = ui.onNodeWithText("Enter a program name.")
        message.assertDoesNotExist()
        name.performTextReplacement("   ")
        ui.onNodeWithText("Save program").performClick()
        message.assertIsDisplayed()
        val rules = ui.onNodeWithText(ui.activity.getString(R.string.invalid_program))
        rules.assertDoesNotExist()
        scrollToEditorField("Rounds")
        ui.onNodeWithText("Rounds").performTextReplacement("0")
        scrollToEditorField("Program name")
        message.assertIsDisplayed()
        name.performTextReplacement("Morning")
        message.assertDoesNotExist()
        ui.onNodeWithText("Save program").performClick()
        rules.assertIsDisplayed()
    }

    @Test fun replacingDraftRequiresConfirmationAndUpdatesTheSelectedId() {
        waitFor("No saved programs yet.")
        val store = (ui.activity.application as WorkoutApplication).workouts
        val saved = WorkoutProgram(ProgramDetails("saved", "Existing", 0, 1, 0, 0), emptyList())
        runBlocking { store.saveProgram(saved) }
        ui.activityRule.scenario.recreate()
        newProgram()
        waitFor("Program name")
        ui.onNodeWithText("Program name").performTextReplacement("Unfinished")
        fun editSaved() {
            tapNavigation("Home")
            ui.onNodeWithText("All programs").performScrollTo().performClick()
            waitFor("Existing")
            ui.onNodeWithContentDescription(ui.activity.getString(R.string.program_actions, "Existing")).performClick()
            ui.onNodeWithText("Edit").performClick()
            waitFor("Keep draft")
        }
        editSaved()
        ui.onNodeWithText("Keep draft").performClick()
        tapNavigation("Programs")
        waitFor("Unfinished")
        editSaved()
        ui.onNodeWithText("Discard changes").performClick()
        waitFor("Program name")
        ui.onNodeWithText("Program name").performTextReplacement("Changed")
        ui.onNodeWithText("Save program").performClick()
        waitFor("Changed")
        runBlocking {
            val only = store.programs().single()
            org.junit.Assert.assertEquals("saved", only.id)
            org.junit.Assert.assertEquals("Changed", only.name)
        }
    }

    private fun addExercise(key: String, name: String, equipment: String = "bodyweight") {
        val store = (ui.activity.application as WorkoutApplication).workouts
        runBlocking {
            store.saveExercise(ExerciseDefinition("custom:$key", name, "Practice slowly", "strength", equipment,
                false, true, true, null))
        }
    }

    @Test fun addsMultipleExercisesWithoutReopeningPicker() {
        addExercise("squat", "Squat")
        addExercise("press", "Press")
        addExercise("row", "Row")
        addExercise("lunge", "Lunge")
        fun label(id: Int, vararg args: Any) = ui.activity.getString(id, *args)
        newProgram()
        ui.onNodeWithText(label(R.string.program_name)).performTextInput("Pair")
        ui.onNodeWithText(label(R.string.add_exercise)).performClick()
        fun addInPicker(name: String) {
            val add = hasContentDescription(label(R.string.picker_add_name, name))
            ui.onNode(hasScrollToIndexAction() and hasAnyAncestor(isDialog())).performScrollToNode(add)
            ui.onNode(add).performScrollTo().performClick()
            ui.onNodeWithContentDescription(label(R.string.picker_added_name, name)).assertIsNotEnabled()
        }
        addInPicker("Press")
        addInPicker("Squat")
        ui.onNodeWithText(label(R.string.picker_done, 2)).assertExists()
        ui.onNode(hasScrollToIndexAction() and hasAnyAncestor(isDialog())).performScrollToIndex(0)
        ui.onNode(androidx.compose.ui.test.hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("Row")
        ui.onNodeWithText(label(R.string.library_result_count, 1)).assertExists()
        ui.onNodeWithText(label(R.string.picker_done, 2)).performClick()
        ui.onNodeWithText(label(R.string.save_program)).performClick()
        waitFor("Pair")
        tapNavigation(label(R.string.exercises))
        waitFor(label(R.string.library_result_count, 4))
        tapNavigation(label(R.string.programs))
        waitFor("Pair")
        val store = (ui.activity.application as WorkoutApplication).workouts
        val initial = runBlocking { requireNotNull(store.program(store.programs().single().id)) }
        org.junit.Assert.assertEquals(listOf("custom:press", "custom:squat"), initial.entries.map { it.exerciseId })
        ui.onNodeWithContentDescription(ui.activity.getString(R.string.program_actions, "Pair")).performClick()
        ui.onNodeWithText(label(R.string.edit_item)).performClick()
        waitFor(label(R.string.program_name))
        ui.onNodeWithText(label(R.string.add_exercise)).performClick()
        addInPicker("Row")
        addInPicker("Lunge")
        ui.onNodeWithText(label(R.string.picker_done, 4)).performClick()
        ui.onNodeWithText(label(R.string.save_program)).performClick()
        waitFor("Pair")
        val updated = runBlocking { requireNotNull(store.program(initial.details.id)) }
        org.junit.Assert.assertEquals(initial.entries, updated.entries.take(2))
        org.junit.Assert.assertEquals(listOf("custom:row", "custom:lunge"), updated.entries.drop(2).map { it.exerciseId })
    }

    @Test fun savesAndReopensAnEditedProgram() {
        addExercise("squat", "Squat")
        addExercise("press", "Press")
        waitFor("No saved programs yet.")
        newProgram()
        ui.onNodeWithText("Program name").performTextInput("Morning")
        tapNavigation("Statistics")
        tapNavigation("Programs")
        waitFor("Morning")
        ui.onNodeWithText("Add exercise").performClick()
        ui.onNodeWithContentDescription("Close exercise picker").performClick()
        waitFor("Morning")
        ui.onNodeWithText("Add exercise").performClick()
        ui.onNode(hasScrollToIndexAction() and hasAnyAncestor(isDialog())).performScrollToNode(hasText("Squat"))
        ui.onNodeWithText("Squat").performScrollTo().performClick()
        ui.onNodeWithText("Repetitions").assertDoesNotExist()
        scrollToEditorField("1. Squat")
        ui.onNodeWithText("1. Squat").performClick()
        scrollToEditorField("Repetitions")
        ui.onNodeWithText("Repetitions").performClick()
        scrollToEditorField("Target repetitions")
        ui.onNodeWithText("Target repetitions").performTextReplacement("12")
        ui.onNodeWithText("Save program").performClick()
        waitFor("Morning")
        ui.activityRule.scenario.recreate()
        waitFor("Morning")
        ui.onNodeWithContentDescription(ui.activity.getString(R.string.program_actions, "Morning")).performClick()
        ui.onNodeWithText("Edit").performClick()
        waitFor("Program name")
        scrollToEditorField("1. Squat")
        ui.onNodeWithText("1. Squat").performClick()
        scrollToEditorField("Target repetitions")
        ui.onNodeWithText("12").assertIsDisplayed()
        scrollToEditorField("Replace exercise")
        ui.onNodeWithText("Replace exercise").performClick()
        ui.onNodeWithText("Press").performClick()
        ui.onNodeWithText("Save program").performClick()
        waitFor("Morning")
        val store = (ui.activity.application as WorkoutApplication).workouts
        runBlocking {
            val entry = store.program(store.programs().single().id)!!.entries.single()
            org.junit.Assert.assertEquals("custom:press", entry.exerciseId)
            org.junit.Assert.assertEquals(12, entry.target)
        }
        tapNavigation("Home")
        waitFor("Start workout")
        ui.onNodeWithText("Start workout").performScrollTo().assertIsDisplayed().performClick()
        waitFor("Get ready")
    }

    private fun scrollToEditorField(label: String) {
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label))
        ui.onNodeWithText(label).performScrollTo()
    }

    @Test fun homeSkipsDeletedProgramsAndRevalidatesBeforeStart() {
        fun label(id: Int) = ui.activity.getString(id)
        waitFor(label(R.string.no_programs))
        addExercise("press", "Press")
        val store = (ui.activity.application as WorkoutApplication).workouts
        val first = WorkoutProgram(ProgramDetails("first", "First saved", 10, 1, 0, 0),
            listOf(ProgramEntry("a", "custom:press", WorkMode.Repetitions, 5, 1, 0)))
        val recent = first.copy(details = first.details.copy(id = "later", name = "Recent"),
            entries = listOf(first.entries.single().copy(id = "b")))
        runBlocking {
            store.saveProgram(first)
            store.saveProgram(recent)
        }
        tapNavigation(label(R.string.home))
        waitFor("First saved")
        val history = SessionDetails("h1", "later", "Old title", 1, 10, "2026-12-01", "UTC", SessionStatus.Completed)
        runBlocking {
            store.recordSession(SessionRecord(history, emptyList()))
            store.recordSession(SessionRecord(history.copy(id = "h2", programId = "deleted", startedAtMillis = 2), emptyList()))
        }
        tapNavigation(label(R.string.home))
        waitFor("Recent")
        runBlocking { store.deleteProgram(recent.details.id) }
        ui.onNodeWithText(label(R.string.player_start)).performClick()
        waitFor("First saved")
        ui.onNodeWithText(label(R.string.home_program_unavailable)).assertExists()
        org.junit.Assert.assertNull(runBlocking { store.activeWorkout() })
    }

    @Test fun savedProgramPreviewIsReadOnlyUntilStartOrEdit() {
        addExercise("press", "Press")
        addExercise("squat", "Squat")
        waitFor("No saved programs yet.")
        val store = (ui.activity.application as WorkoutApplication).workouts
        val program = WorkoutProgram(ProgramDetails("preview", "Strength", 30, 3, 0, 0), listOf(
            ProgramEntry("a", "custom:press", WorkMode.Repetitions, 8, 2, 15, 2.5),
            ProgramEntry("b", "custom:squat", WorkMode.Timed, 45, 1, 0)))
        runBlocking { store.saveProgram(program) }
        ui.activityRule.scenario.recreate()
        waitFor("4 min 15 s + 6 repetition sets")
        tapNavigation("Programs")
        waitFor("Strength")
        ui.onNodeWithText("4 min 15 s + 6 repetition sets").assertExists()
        ui.onNodeWithText("Details").performClick()
        waitFor("1. Press")
        ui.onNode(hasText("4 min 15 s + 6 repetition sets") and hasAnyAncestor(isDialog())).assertExists()
        ui.activityRule.scenario.recreate()
        waitFor("1. Press")
        ui.onNodeWithContentDescription("Close program details").performClick()
        ui.onNodeWithText("Details").performClick()
        waitFor("1. Press")
        val inPreview = hasAnyAncestor(isDialog())
        val remove = ui.activity.getString(R.string.remove_item)
        ui.onNode(hasScrollToIndexAction() and inPreview).performScrollToNode(hasText(remove))
        ui.onNode(hasText(remove) and inPreview).performClick()
        ui.activityRule.scenario.recreate()
        waitFor("Cancel")
        ui.onNodeWithText("Cancel").performClick()
        waitFor("Edit")
        for (text in listOf("Rounds: 3", "8 reps", "Sets: 2", "Rest: 15 s", "Weight: 2.5 kg", "2. Squat", "45 s")) {
            ui.onNode(hasScrollToIndexAction() and inPreview).performScrollToNode(hasText(text))
            ui.onNode(hasText(text) and inPreview).assertIsDisplayed()
        }
        runBlocking {
            org.junit.Assert.assertEquals(program.entries, store.program("preview")!!.entries)
            org.junit.Assert.assertNull(store.activeWorkout())
            org.junit.Assert.assertTrue(store.sessionLog().isEmpty())
        }
        ui.onNodeWithText("Edit").performClick()
        waitFor("Program name")
        ui.onNodeWithText("Strength").assertIsDisplayed()
        ui.onNodeWithText("Cancel").performClick()
        waitFor("Details")
        ui.onNodeWithText("Details").performClick()
        waitFor("1. Press")
        ui.onNode(hasText("Start workout") and inPreview).performClick()
        waitFor("Get ready")
    }

    @Test
    @Config(qualifiers = "uk")
    fun ukrainianProgramCardOpensEditor() {
        addExercise("squat", "Squat")
        waitFor(ui.activity.getString(R.string.no_programs))
        val store = (ui.activity.application as WorkoutApplication).workouts
        val name = "Ранкове тренування на все тіло"
        runBlocking {
            store.saveProgram(WorkoutProgram(ProgramDetails("morning", name, 0, 1, 0, 0),
                listOf(ProgramEntry("first", "custom:squat", WorkMode.Repetitions, 8, 1, 0))))
        }
        ui.activityRule.scenario.recreate()
        tapNavigation(ui.activity.getString(R.string.programs))
        waitFor(name)
        ui.onNodeWithText(ui.activity.getString(R.string.player_start)).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText(ui.activity.getString(R.string.edit_item)).assertDoesNotExist()
        ui.onNodeWithContentDescription(ui.activity.getString(R.string.program_actions, name)).performClick()
        ui.onNodeWithText(ui.activity.getString(R.string.remove_item)).performClick()
        ui.onNodeWithText(ui.activity.getString(R.string.cancel_edit)).performClick()
        waitFor(name)
        ui.onNodeWithContentDescription(ui.activity.getString(R.string.program_actions, name)).performClick()
        ui.onNodeWithText(ui.activity.getString(R.string.move_up)).assertIsNotEnabled()
        ui.onNodeWithText(ui.activity.getString(R.string.move_down)).assertIsNotEnabled()
        ui.onNodeWithText(ui.activity.getString(R.string.duplicate_program_item)).performClick()
        waitFor(ui.activity.getString(R.string.copy_name, name))
        ui.onNodeWithText(ui.activity.getString(R.string.cancel_edit)).performClick()
        waitFor(name)
        ui.onNodeWithContentDescription(ui.activity.getString(R.string.program_actions, name)).performClick()
        ui.onNodeWithText(ui.activity.getString(R.string.edit_item)).performClick()
        waitFor(ui.activity.getString(R.string.program_name))
        ui.onNodeWithText(name).assertIsDisplayed()
    }

    @Test fun artworkDraftSurvivesRecreationAndBackDiscardsPrivateCopy() {
        val context = ui.activity.application
        val uri = android.net.Uri.parse("content://picker/new-art")
        val bytes = java.io.ByteArrayOutputStream().apply {
            android.graphics.Bitmap.createBitmap(5, 7, android.graphics.Bitmap.Config.ARGB_8888)
                .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, this)
        }.toByteArray()
        val resolver = org.robolectric.Shadows.shadowOf(context.contentResolver)
        resolver.registerInputStreamSupplier(uri) { bytes.inputStream() }
        addExercise("draft", "Artwork draft")
        tapNavigation("Exercises")
        waitFor("Artwork draft")
        ui.onNodeWithText("Artwork draft").performScrollTo().performClick()
        ui.onNodeWithText("Change illustration").performScrollTo().performClick()
        ui.onNodeWithText(context.getString(R.string.choose_image)).performClick()
        ui.runOnIdle {
            val activity = org.robolectric.Shadows.shadowOf(ui.activity)
            val request = activity.nextStartedActivityForResult.intent
            org.junit.Assert.assertTrue(request.getBooleanExtra(android.content.Intent.EXTRA_LOCAL_ONLY, false))
            org.junit.Assert.assertTrue("image/gif" in request.getStringArrayExtra(android.content.Intent.EXTRA_MIME_TYPES)!!)
            activity.receiveResult(request, android.app.Activity.RESULT_OK, android.content.Intent().setData(uri))
        }
        val directory = java.io.File(context.cacheDir, "artwork-drafts")
        waitFor(context.getString(R.string.image_selected))
        val draft = directory.listFiles()!!.single()
        resolver.registerInputStreamSupplier(uri) { throw java.io.FileNotFoundException() }
        ui.activityRule.scenario.recreate()
        waitFor(context.getString(R.string.image_selected))
        org.junit.Assert.assertEquals(7, android.graphics.BitmapFactory.decodeFile(draft.path).height)
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        waitFor("Artwork draft")
        org.junit.Assert.assertFalse(draft.exists())
    }

    @Test fun replacingArtworkThenEditingMetadataPreservesOriginal() {
        val app = ui.activity.application as WorkoutApplication
        val key = "${java.util.UUID.randomUUID()}.png"
        val file = java.io.File(app.filesDir, "exercise-images/$key")
        file.parentFile!!.mkdirs()
        val bytes = java.io.ByteArrayOutputStream().use { output ->
            val bitmap = android.graphics.Bitmap.createBitmap(4, 4, android.graphics.Bitmap.Config.ARGB_8888)
            check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output))
            bitmap.recycle()
            output.toByteArray()
        }
        file.writeBytes(bytes)
        val exercise = ExerciseDefinition("custom:photo", "Saved photo", "Cue", "strength", "bodyweight",
            false, true, true, key)
        runBlocking { app.workouts.saveExercise(exercise) }
        tapNavigation("Exercises")
        waitFor("Saved photo")
        ui.onNodeWithText("Saved photo").performClick()
        ui.onNodeWithText("Change illustration").performScrollTo().performClick()
        val uri = android.net.Uri.parse("content://picker/new-image")
        org.robolectric.Shadows.shadowOf(app.contentResolver).registerInputStreamSupplier(uri) { bytes.inputStream() }
        ui.onNodeWithText(app.getString(R.string.choose_image)).performScrollTo().performClick()
        ui.runOnIdle {
            val activity = org.robolectric.Shadows.shadowOf(ui.activity)
            val request = activity.nextStartedActivityForResult.intent
            activity.receiveResult(request, android.app.Activity.RESULT_OK,
                android.content.Intent().setData(uri))
        }
        waitFor(app.getString(R.string.image_selected))
        ui.activityRule.scenario.recreate()
        waitFor("Save")
        ui.onNodeWithText("Save").performClick()
        waitFor("Edit")
        ui.onNodeWithText("Edit").performScrollTo().performClick()
        ui.onNodeWithText("Exercise name").performTextReplacement("Updated photo")
        ui.onNodeWithText("Save exercise").performScrollTo().performClick()
        waitFor("Updated photo")
        org.junit.Assert.assertEquals(key, runBlocking { app.workouts.exercises().single { it.id == exercise.id }.media })
        org.junit.Assert.assertArrayEquals(bytes, file.readBytes())
    }

    @Test fun savesRenamesAndArchivesCustomExercise() {
        tapNavigation("Exercises")
        waitFor("Create exercise")
        ui.onNodeWithText("Create exercise").performClick()
        ui.onNodeWithText("Exercise name").performTextInput("Door press")
        ui.onNodeWithText("Instructions").performTextInput("Press slowly")
        ui.onNodeWithText("Save exercise").performScrollTo().performClick()
        waitFor("Door press")
        ui.onNodeWithText("Door press").performClick()
        ui.onNodeWithText("Edit").performScrollTo().performClick()
        ui.onNodeWithText("Exercise name").performTextReplacement("Wall press")
        ui.onNodeWithText("Save exercise").performScrollTo().performClick()
        waitFor("Wall press")
        ui.activityRule.scenario.recreate()
        waitFor("Wall press")
        val store = (ui.activity.application as WorkoutApplication).workouts
        runBlocking {
            val exercise = store.exercises().single { it.name == "Wall press" }
            store.saveProgram(WorkoutProgram(ProgramDetails("saved", "Existing program", 0, 1, 0, 0),
                listOf(ProgramEntry("entry", exercise.id, WorkMode.Repetitions, 4, 1, 0))))
        }
        ui.onNodeWithText("Wall press").performClick()
        ui.onNodeWithText("Edit").performScrollTo().performClick()
        ui.onNodeWithText("Archive exercise").performScrollTo().performClick()
        ui.onNode(hasText("Archive exercise") and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.isDialog())).performClick()
        waitFor("Search exercises")
        ui.onNodeWithText("Wall press").assertDoesNotExist()
        tapNavigation("Home")
        waitFor("Start workout")
        ui.onNodeWithText("Start workout").performClick()
        waitFor("Wall press")
        ui.onNodeWithText("Confirm set").performScrollTo().performClick()
        waitFor("Workout complete")
        runBlocking {
            val step = store.session(store.sessionLog().single().id)!!.steps.single()
            org.junit.Assert.assertEquals("Wall press", step.exerciseName)
            org.junit.Assert.assertEquals(4, step.actualReps)
        }
    }

    @Test fun playsMixedProgramAndRetainsPauseOnRecreation() {
        addExercise("squat", "Squat")
        addExercise("lunge", "Lunge")
        val manager = ui.activity.getSystemService(android.app.NotificationManager::class.java)
        org.robolectric.Shadows.shadowOf(manager).setNotificationsEnabled(false)
        waitFor("No saved programs yet.")
        val store = (ui.activity.application as WorkoutApplication).workouts
        val timed = ProgramEntry("one", "custom:lunge", WorkMode.Timed, 3600, 1, 300)
        runBlocking {
            store.saveProgram(WorkoutProgram(ProgramDetails("mixed", "Mixed", 0, 1, 0, 0),
                listOf(timed, timed.copy(id = "two", exerciseId = "custom:squat", mode = WorkMode.Repetitions, target = 5))))
        }
        ui.activityRule.scenario.recreate()
        waitFor("Start workout")
        ui.onNodeWithText("Start workout").performClick()
        waitFor("Pause")
        ui.onNodeWithText("Workout notifications are disabled. Use the controls here.").assertExists()
        ui.onNodeWithText("Pause").assertIsDisplayed().performClick()
        ui.activityRule.scenario.recreate()
        waitFor("Paused")
        ui.onNodeWithText("Resume").assertIsDisplayed().performClick()
        waitFor("Pause")
        ui.onNodeWithText("Skip").assertIsDisplayed().performClick()
        waitFor("Rest")
        ui.onNodeWithText(ui.activity.getString(R.string.player_next, "Squat")).assertExists()
        ui.onNodeWithText("Skip").assertIsDisplayed().performClick()
        waitFor("Completed repetitions")
        for (invalid in listOf("", "0", "-1", "2.5", "2147483648")) {
            ui.onNodeWithText("Completed repetitions").performScrollTo().performTextReplacement(invalid)
            ui.onNodeWithText("Confirm set").assertIsNotEnabled()
            ui.onNodeWithText("Enter at least 1 repetition or skip the set.").assertExists()
        }
        ui.onNodeWithText("Completed repetitions").performScrollTo().performTextReplacement("4")
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.onNodeWithText("Keep training").performClick()
        ui.onNodeWithText("Confirm set").performScrollTo().performClick()
        waitFor("Partially completed")
        ui.onNodeWithText("Partially completed").assertIsDisplayed()
        ui.onNodeWithText("Sets completed: 1 of 2").assertExists()
        ui.onNodeWithText("Skipped: 1").assertExists()
        ui.onNodeWithText("Without a result: 0").assertExists()
        runBlocking {
            val record = store.session(store.sessionLog().single().id)!!
            org.junit.Assert.assertEquals(listOf("custom:lunge", "custom:squat"), record.steps.map { it.exerciseId })
            org.junit.Assert.assertEquals(listOf(StepStatus.Skipped, StepStatus.Completed), record.steps.map { it.status })
            org.junit.Assert.assertEquals(4, record.steps.last().actualReps)
        }
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Set skipped"))
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Set completed"))
        ui.onNodeWithText("Statistics").assertIsDisplayed().performClick()
        waitFor("Completed workouts: 0")
        tapNavigation("Home")
        waitFor("Start workout")
        ui.onNodeWithText("Start workout").performClick()
        waitFor("Pause")
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.onNode(androidx.compose.ui.test.hasText("Stop workout") and
            androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.isDialog())).performClick()
        waitFor("Workout stopped")
        ui.onNodeWithText("Sets completed: 0 of 2").assertExists()
        ui.onNodeWithText("Skipped: 0").assertExists()
        ui.onNodeWithText("Without a result: 2").assertExists()
        ui.onNodeWithText("Statistics").assertDoesNotExist()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("No set result"))
        ui.onNodeWithText("Home").assertIsDisplayed().performClick()
        tapNavigation("Statistics")
        ui.onNodeWithText("History").performClick()
        waitFor("Next month")
        org.junit.Assert.assertEquals(1, runBlocking { store.sessionLog().size })
        scrollHistoryTo("Partially completed")
    }

    @Test fun stoppingInRestOrSkippingLastSetDistinguishesMissingFromSkipped() {
        addExercise("press", "Press")
        waitFor("No saved programs yet.")
        val store = (ui.activity.application as WorkoutApplication).workouts
        val set = ProgramEntry("rep", "custom:press", WorkMode.Repetitions, 8, 2, 60)
        runBlocking { store.saveProgram(WorkoutProgram(ProgramDetails("two", "Pair", 0, 1, 0, 0), listOf(set))) }
        ui.activityRule.scenario.recreate()
        for (skipLast in listOf(false, true)) {
            waitFor("Start workout")
            ui.onNodeWithText("Start workout").performClick()
            waitFor("Confirm set")
            ui.onNodeWithText("Confirm set").performScrollTo().performClick()
            waitFor("Rest")
            if (skipLast) {
                ui.onNodeWithText("Skip").performClick()
                waitFor("Confirm set")
                ui.onNodeWithText("Skip").performClick()
            } else {
                ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
                ui.onNode(hasText("Stop workout") and hasAnyAncestor(isDialog())).performClick()
            }
            waitFor("50%")
            ui.onNodeWithText("Sets completed: 1 of 2").assertExists()
            ui.onNodeWithText(if (skipLast) "Skipped: 1" else "Without a result: 1").assertExists()
            ui.onNodeWithText("Statistics").performClick()
            waitFor("History")
            tapNavigation("Home")
        }
        runBlocking {
            val records = store.sessionLog().map { store.session(it.id)!! }
            org.junit.Assert.assertEquals(2, records.size)
            org.junit.Assert.assertEquals(listOf(1, 2), records.map { it.steps.size }.sorted())
            org.junit.Assert.assertTrue(records.all { it.steps.first().restElapsedMillis != null })
        }
        waitFor("Start workout")
        ui.onNodeWithText("Start workout").performClick()
        waitFor("Confirm set")
        ui.onNodeWithText("Pause").performClick()
        waitFor("Resume")
        ui.onNodeWithText("Skip").assertIsNotEnabled()
        ui.onNodeWithText("Resume").performClick()
        waitFor("Pause")
        ui.onNodeWithText("Skip").performClick()
        waitFor("Rest")
        ui.onNodeWithText("Skip").performClick()
        waitFor("Confirm set")
        ui.onNodeWithText("Skip").performClick()
        waitFor("Skipped: 2")
        ui.onNodeWithText("Statistics").assertDoesNotExist()
        ui.onNodeWithText("Home").performClick()
        org.junit.Assert.assertEquals(2, runBlocking { store.sessionLog().size })
    }

    @Test fun weeklyChartSeparatesStartsOnEitherSideOfLocalMidnight() {
        waitFor("No saved programs yet.")
        val store = (ui.activity.application as WorkoutApplication).workouts
        val today = java.time.LocalDate.now()
        val zone = java.time.ZoneId.of("America/New_York")
        val midnight = today.atStartOfDay(zone)
        runBlocking {
            for (start in listOf(midnight.minusSeconds(1), midnight.plusSeconds(1))) {
                val millis = start.toInstant().toEpochMilli()
                store.recordSession(SessionRecord(SessionDetails("id:$millis", "p", "Midnight", millis,
                    millis + 2000, start.toLocalDate().toString(), zone.id, SessionStatus.Completed),
                    listOf(PerformedStep("entry", "builtin:squat", "Squat", 1, 1, WorkMode.Timed, 2,
                        StepStatus.Completed, 2000, null, null))))
            }
        }
        tapNavigation("Statistics")
        waitFor("Completed workouts: 2")
        val locale = ui.activity.resources.configuration.locales[0]
        val todayLabel = today.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT_STANDALONE, locale)
        scrollHistoryTo(todayLabel)
        val bars = ui.onAllNodesWithText("1").fetchSemanticsNodes().sortedBy { it.boundsInRoot.left }
        org.junit.Assert.assertEquals(2, bars.size)
        for ((index, date) in listOf(today.minusDays(1), today).withIndex()) {
            val label = date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT_STANDALONE, locale)
            val day = ui.onNodeWithText(label).fetchSemanticsNode()
            org.junit.Assert.assertEquals(day.boundsInRoot.center.x, bars[index].boundsInRoot.center.x, 1f)
        }
    }

    @Test
    fun historyFiltersOriginalDatesAndShowsSnapshotsAfterProgramDeletion() {
        waitFor("No saved programs yet.")
        val store = (ui.activity.application as WorkoutApplication).workouts
        val details = SessionDetails("old", "p", "First routine", 0, 10_000, "1969-12-31", "America/Los_Angeles", SessionStatus.Completed)
        val set = PerformedStep("e", "custom:x", "Original exercise", 1, 1, WorkMode.Repetitions, 10,
            StepStatus.Completed, 4321, 7, 2.5, 350)
        runBlocking {
            val program = WorkoutProgram(ProgramDetails("p", details.programName, 0, 1, 0, 0), emptyList())
            store.saveProgram(program)
            store.recordSession(SessionRecord(details, listOf(set, set.copy(setNumber = 2,
                status = StepStatus.Skipped, actualReps = null, actualWeightKg = null))))
            store.saveProgram(program.copy(details = program.details.copy(name = "Renamed routine")))
            store.recordSession(SessionRecord(details.copy(id = "new", programName = "Renamed routine",
                localDate = "1970-01-01", startedAtMillis = 86_400_000, endedAtMillis = 86_401_000, status = SessionStatus.Cancelled), emptyList()))
            store.deleteProgram("p")
            store.recordSession(SessionRecord(details.copy(id = "other", programId = "other", programName = "Other routine"), emptyList()))
        }
        tapNavigation("Statistics")
        ui.onNodeWithText("History").performClick()
        waitFor("Next month")
        scrollHistoryTo("All programs")
        ui.onNodeWithText("All programs").performClick()
        ui.onNode(hasText("Renamed routine") and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.isPopup())).performClick()
        ui.onNodeWithText("Other routine").assertDoesNotExist()
        ui.onNodeWithText("All dates").performClick()
        val locale = ui.activity.resources.configuration.locales[0]
        val date = java.time.LocalDate.parse(details.localDate).format(java.time.format.DateTimeFormatter
            .ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).withLocale(locale))
        ui.onNodeWithText(date).performClick()
        ui.onNodeWithText("All outcomes").performClick()
        ui.onNodeWithText("Workout stopped").performClick()
        scrollHistoryTo("No sessions match these filters.")
        ui.onNodeWithText("Workout stopped").performClick()
        ui.onNodeWithText("Session ended").performClick()
        scrollHistoryTo("First routine")
        ui.onNodeWithText("First routine").performClick()
        waitFor("Completed sets: 1 · Skipped: 1")
        ui.onNodeWithText("Confirmed repetitions: 7").assertExists()
        ui.onNodeWithText("Recorded weight: 2.5 kg").assertExists()
        ui.activityRule.scenario.recreate()
        waitFor("Completed sets: 1 · Skipped: 1")
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Set skipped"))
        ui.onNodeWithText("Set skipped").assertIsDisplayed()
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        scrollHistoryTo("First routine")
        ui.onNodeWithText("Other routine").assertDoesNotExist()
    }

    @Test
    fun progressShowsRecordedExerciseResultsAndReturnsFromSession() {
        waitFor("No saved programs yet.")
        tapNavigation("Statistics")
        waitFor("Completed workouts: 0")
        scrollHistoryTo("No recorded exercise sets yet.")
        ui.onNodeWithText("History").performClick()
        val store = (ui.activity.application as WorkoutApplication).workouts
        val details = SessionDetails("s", "p", "Workout", 0, 5000, "1970-01-01", "UTC", SessionStatus.Completed)
        val step = PerformedStep("e", "custom:x", "Test exercise", 1, 1, WorkMode.Repetitions,
            10, StepStatus.Completed, 3210, 7, 2.5)
        runBlocking { store.recordSession(SessionRecord(details, listOf(step))) }
        ui.onNodeWithText("Progress").performClick()
        waitFor("Completed workouts: 1")
        scrollHistoryTo("Test exercise")
        ui.onNodeWithText("Test exercise").performClick()
        waitFor("Completed sets: 1")
        ui.onNodeWithText("Confirmed repetitions: 7").assertExists()
        ui.onNodeWithText("Heaviest recorded weight: 2.5 kg").assertExists()
        ui.onNodeWithText(" · Workout", substring = true).performClick()
        waitFor("Completed sets: 1 · Skipped: 0")
        ui.activityRule.scenario.recreate()
        ui.onNodeWithText("Back to sessions").performClick()
        waitFor("Completed sets: 1")
    }

    @Test
    fun calendarUsesRecordedDayAcrossYearBoundaryAndOpensEachSession() {
        waitFor("No saved programs yet.")
        val store = (ui.activity.application as WorkoutApplication).workouts
        val day = java.time.LocalDate.of(2023, 12, 31)
        val start = java.time.Instant.parse("2024-01-01T03:00:00Z").toEpochMilli()
        val session = SessionDetails("one", "p", "Evening", start, start + 1000, day.toString(),
            "America/New_York", SessionStatus.Completed)
        runBlocking {
            store.recordSession(SessionRecord(session, emptyList()))
            store.recordSession(SessionRecord(session.copy(id = "two", programName = "Second"), emptyList()))
        }
        val locale = ui.activity.resources.configuration.locales[0]
        fun format(d: java.time.LocalDate, style: java.time.format.FormatStyle) =
            java.time.format.DateTimeFormatter.ofLocalizedDate(style).withLocale(locale).format(d)
        tapNavigation("Statistics")
        ui.onNodeWithText("History").performClick()
        waitFor("Next month")
        scrollHistoryTo("All dates")
        ui.onNodeWithText("All dates").performClick()
        ui.onNodeWithText(format(day, java.time.format.FormatStyle.MEDIUM)).performClick()
        scrollHistoryTo("Next month")
        val mark = "${format(day, java.time.format.FormatStyle.FULL)}, workouts recorded"
        ui.onNode(androidx.compose.ui.test.hasContentDescription(mark)).assertIsSelected()
        val list = ui.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText("Second"))
        ui.onNodeWithText("Second").performClick()
        waitFor("Completed sets: 0 · Skipped: 0")
        ui.activityRule.scenario.recreate()
        waitFor("Back to sessions")
        ui.onNodeWithText("Back to sessions").performClick()
        scrollHistoryTo("Evening")
        ui.onNodeWithText("Evening").assertExists()
        list.performScrollToNode(hasText("Next month"))
        ui.onNodeWithText("Next month").performScrollTo().performClick()
        ui.onNode(androidx.compose.ui.test.hasContentDescription(format(day.plusDays(1), java.time.format.FormatStyle.FULL))).assertIsSelected()
        list.performScrollToNode(hasText("No sessions on this date."))
        list.performScrollToNode(hasText("Previous month"))
        ui.onNodeWithText("Previous month").performScrollTo().performClick()
        ui.onNode(androidx.compose.ui.test.hasContentDescription(mark)).performScrollTo().performClick()
        scrollHistoryTo("Evening")
        scrollHistoryTo(format(day, java.time.format.FormatStyle.MEDIUM))
        ui.onNodeWithText(format(day, java.time.format.FormatStyle.MEDIUM)).performClick()
        ui.onNodeWithText("All dates").performClick()
        scrollHistoryTo("Second")
    }

    @Test
    fun settingsBacksUpAndRequiresConfirmationBeforeReplacingWorkouts() {
        waitFor("No saved programs yet.")
        val app = ui.activity.application as WorkoutApplication
        val uri = android.net.Uri.parse("content://picker/workout-backup.zip")
        val bytes = java.io.ByteArrayOutputStream()
        val resolver = org.robolectric.Shadows.shadowOf(app.contentResolver)
        resolver.registerOutputStream(uri, bytes)
        resolver.registerInputStreamSupplier(uri) { bytes.toByteArray().inputStream() }
        val record = SessionRecord(SessionDetails("one", "old", "Old program", 0, 5000,
            "1970-01-01", "UTC", SessionStatus.Completed), emptyList())
        runBlocking { app.workouts.recordSession(record) }
        fun choose(button: String, action: String) {
            ui.onNodeWithText(button).performScrollTo().performClick()
            ui.runOnIdle {
                val activity = org.robolectric.Shadows.shadowOf(ui.activity)
                val request = activity.nextStartedActivityForResult.intent
                org.junit.Assert.assertEquals(action, request.action)
                org.junit.Assert.assertTrue(request.getBooleanExtra(android.content.Intent.EXTRA_LOCAL_ONLY, false))
                activity.receiveResult(request, android.app.Activity.RESULT_OK, android.content.Intent().setData(uri))
            }
        }
        tapNavigation("Settings")
        choose("Export local backup", android.content.Intent.ACTION_CREATE_DOCUMENT)
        waitFor("Backup saved.")
        runBlocking { app.workouts.recordSession(record.copy(details = record.details.copy(id = "two"))) }
        choose("Restore from file", android.content.Intent.ACTION_OPEN_DOCUMENT)
        waitFor("Replace workout data?")
        ui.onNodeWithText("Sessions: 1\n", substring = true).assertExists()
        ui.onNodeWithText("Cancel").performClick()
        org.junit.Assert.assertEquals(2, runBlocking { app.workouts.sessionLog().size })
        choose("Restore from file", android.content.Intent.ACTION_OPEN_DOCUMENT)
        waitFor("Replace workout data?")
        ui.activityRule.scenario.recreate()
        waitFor("Replace workout data?")
        ui.onNodeWithText("Sessions: 1\n", substring = true).assertExists()
        ui.onNodeWithText("Replace workout data").performClick()
        waitFor("Workout data restored.")
        org.junit.Assert.assertEquals(listOf(record.details), runBlocking { app.workouts.sessionLog() })
    }

    @Test
    fun manualUpdateFailureLeavesWorkoutNavigationAvailable() {
        tapNavigation("Settings")
        ui.onNodeWithText("Check for updates").performScrollTo().performClick()
        waitFor("Could not reach the update server. Check your connection and try again.")
        tapNavigation("Home")
        waitFor("No saved programs yet.")
    }

    @Test
    @Config(qualifiers = "uk-w360dp-h640dp")
    fun exerciseLibraryShowsVerticallyOrderedRows() {
        addExercise("a", "Присідання")
        addExercise("b", "Зворотні випади")
        tapNavigation("Вправи")
        waitFor("Знайдено: 2")
        val squat = ui.onNodeWithText("Присідання").fetchSemanticsNode().boundsInRoot
        val lunge = ui.onNodeWithText("Зворотні випади").fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(squat.bottom <= lunge.top)
        org.junit.Assert.assertEquals(squat.left, lunge.left, 0f)
    }

    @Test fun cleanInstallHasNoExercisesOrPrograms() {
        waitFor("No saved programs yet.")
        tapNavigation("Exercises")
        waitFor("Results: 0")
        ui.onNodeWithText("Create exercise").assertIsDisplayed()
    }

    @Test
    fun equipmentAndNameFilterOpenLocalExerciseDetails() {
        addExercise("curl", "Dumbbell Biceps Curl", "dumbbells")
        addExercise("squat", "Squat")
        tapNavigation("Exercises")
        waitFor("All equipment")
        ui.onNodeWithText("All equipment").performClick()
        ui.onNodeWithText("Dumbbells").performClick()
        ui.onNodeWithText("All categories").performClick()
        ui.onNodeWithText("Strength").performClick()
        val clear = ui.onNodeWithContentDescription("Clear search")
        clear.assertDoesNotExist()
        for (query in listOf("curl", "absent exercise")) {
            ui.onNodeWithText("Search exercises").performTextInput(query)
            clear.performClick()
            clear.assertDoesNotExist()
            ui.onNodeWithText("Dumbbells").assertExists()
            ui.onNodeWithText("Strength").assertExists()
            ui.onNodeWithText("Dumbbell Biceps Curl").assertExists()
        }
        ui.onNodeWithText("Search exercises").performTextInput("curl")
        tapNavigation("Home")
        tapNavigation("Exercises")
        waitFor("curl")
        ui.onNodeWithText("Dumbbell Biceps Curl").performClick()
        ui.onNodeWithText("Repetitions").performScrollTo().assertIsDisplayed()
        val instructions = "Practice slowly"
        ui.onNodeWithText(instructions).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Dumbbell Biceps Curl").performScrollTo().performClick()
        ui.onNodeWithText(instructions).assertDoesNotExist()
        ui.onNodeWithText("Dumbbell Biceps Curl").assertIsDisplayed()
        ui.onNodeWithText("Squat").assertDoesNotExist()
    }
}

class OfflineApplication : WorkoutApplication() {
    override suspend fun loadCatalog(resources: android.content.res.Resources) = workouts.exercises()
    override val updateChecks by lazy {
        dev.saviola.personalworkout.updates.UpdateChecks(this, 2, { throw java.io.IOException("Offline fixture") })
    }
}
