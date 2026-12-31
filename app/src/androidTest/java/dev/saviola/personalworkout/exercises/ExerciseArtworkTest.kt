package dev.saviola.personalworkout.exercises

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.Animatable
import android.widget.ImageView
import androidx.core.view.descendants
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.compose.setContent
import dev.saviola.personalworkout.MainActivity
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class ExerciseArtworkTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun switchingExercisesReleasesEveryPreviousAnimation() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assumeTrue(context.packageName.endsWith(".testbuild"))
        val directory = File(context.filesDir, "exercise-images").also { it.mkdirs() }
        val files = listOf("gif", "webp").map { format ->
            File(directory, "${UUID.randomUUID()}.$format").also { file ->
                instrumentation.context.assets.open("artwork/red-blue-loop.$format").use { input ->
                    file.outputStream().use { input.copyTo(it) }
                }
            }
        }
        val selected = mutableStateOf(0)
        val observed = mutableListOf<Pair<ImageView, Animatable>>()
        fun oldAnimationsReleased() = observed.all { (view, animation) ->
            !animation.isRunning && view.drawable !== animation
        }
        try {
            ui.activityRule.scenario.onActivity { it.setContent {
                val index = selected.value
                if (index >= 0) ExercisePicture(files[index % files.size].name, "custom:exercise-$index")
            } }
            for (index in 0..20) {
                ui.runOnIdle { selected.value = index }
                ui.waitUntil(5000) {
                    ui.runOnIdle {
                        val root = ui.activity.findViewById<android.view.ViewGroup>(android.R.id.content)
                        val view = root.descendants.filterIsInstance<ImageView>()
                            .singleOrNull { (it.drawable as? Animatable)?.isRunning == true }
                        val animation = view?.drawable as? Animatable
                        if (view != null && animation != null && oldAnimationsReleased() &&
                            observed.none { it.second === animation }) {
                            observed.add(view to animation)
                            true
                        } else false
                    }
                }
            }
            ui.runOnIdle { selected.value = -1 }
            ui.waitUntil(5000) { ui.runOnIdle { oldAnimationsReleased() } }
            org.junit.Assert.assertEquals(21, observed.size)
        } finally {
            files.forEach { it.delete() }
        }
    }

    @Test fun fullViewLoopsAndHonorsBothPauseControls() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assumeTrue(context.packageName.endsWith(".testbuild"))
        val directory = File(context.filesDir, "exercise-images").also { it.mkdirs() }
        val files = listOf("gif", "webp").map { format ->
            File(directory, "${UUID.randomUUID()}.$format").also { file ->
                instrumentation.context.assets.open("artwork/red-blue-loop.$format").use { input ->
                    file.outputStream().use { input.copyTo(it) }
                }
            }
        }
        val source = mutableStateOf(files.first().name)
        val workoutPaused = mutableStateOf(false)
        val thumbnail = mutableStateOf(false)
        fun pixel(): Int {
            val pixels = ui.onNodeWithTag("motion").captureToImage().toPixelMap()
            return pixels[pixels.width / 2, pixels.height / 3].toArgb()
        }
        fun awaitColor(color: Int) = ui.waitUntil(5000) { pixel() == color }
        try {
            ui.activityRule.scenario.onActivity { it.setContent {
                Box(Modifier.size(180.dp).testTag("motion")) {
                    if (thumbnail.value) ExerciseThumbnail("custom:motion", source.value)
                    else ExercisePicture(source.value, "custom:motion", workoutPaused = workoutPaused.value)
                }
            } }
            for (file in files) {
                ui.runOnIdle { source.value = file.name; thumbnail.value = false }
                awaitColor(Color.BLUE)
                awaitColor(Color.RED)
                ui.onNodeWithText(ui.activity.getString(dev.saviola.personalworkout.R.string.pause_artwork)).performClick()
                val frozen = pixel()
                ui.runOnIdle { workoutPaused.value = true }
                ui.runOnIdle { workoutPaused.value = false }
                repeat(4) {
                    android.os.SystemClock.sleep(130)
                    org.junit.Assert.assertEquals(frozen, pixel())
                }
                ui.onNodeWithText(ui.activity.getString(dev.saviola.personalworkout.R.string.resume_artwork)).performClick()
                awaitColor(Color.BLUE)
                ui.runOnIdle { workoutPaused.value = true }
                val pausedFrame = pixel()
                android.os.SystemClock.sleep(310)
                org.junit.Assert.assertEquals(pausedFrame, pixel())
                ui.runOnIdle { workoutPaused.value = false; thumbnail.value = true }
                awaitColor(Color.RED)
                ui.onNodeWithText(ui.activity.getString(dev.saviola.personalworkout.R.string.pause_artwork)).assertDoesNotExist()
            }
        } finally {
            files.forEach { it.delete() }
        }
    }

    @Test fun restoreOriginalRequiresConfirmationAndDisappearsAfterReset() {
        val exercise = catalog.first().definition(ui.activity.resources)
        val overrides = mutableStateOf(mapOf(exercise.id to "missing.png"))
        val label = ui.activity.getString(dev.saviola.personalworkout.R.string.restore_artwork)
        ui.activityRule.scenario.onActivity { it.setContent {
            CompositionLocalProvider(LocalArtworkOverrides provides overrides.value) {
                ExerciseDetails(exercise, edit = {}, changeArtwork = {}) { id, key ->
                    org.junit.Assert.assertEquals(exercise.id, id)
                    org.junit.Assert.assertEquals("missing.png", key)
                    overrides.value = emptyMap()
                }
            }
        } }
        ui.onNodeWithText(label).performClick()
        ui.onNodeWithText(ui.activity.getString(dev.saviola.personalworkout.R.string.cancel_edit)).performClick()
        ui.onNodeWithText(label).performClick()
        ui.onNode(hasText(label) and hasAnyAncestor(isDialog())).performClick()
        ui.onNodeWithText(label).assertDoesNotExist()
    }

    @Test fun staticImagesAndFallbackReplaceEachOtherInBothSizes() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(app.packageName.endsWith(".testbuild"))
        val directory = File(app.filesDir, "exercise-images").also { it.mkdirs() }
        val png = File(directory, "${UUID.randomUUID()}.png")
        val bad = File(directory, "${UUID.randomUUID()}.png")
        try {
            val image = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            image.eraseColor(Color.MAGENTA)
            png.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            image.recycle()
            bad.writeText("invalid")
            val thumbnail = mutableStateOf(true)
            val source = mutableStateOf("custom:test" to png.name)
            val overrides = mutableStateOf(emptyMap<String, String>())
            ui.activityRule.scenario.onActivity { it.setContent {
                Box(Modifier.size(120.dp).testTag("art")) {
                    val (id, file) = source.value
                    CompositionLocalProvider(LocalArtworkOverrides provides overrides.value) {
                        if (thumbnail.value) ExerciseThumbnail(id, file) else ExercisePicture(file, id)
                    }
                }
            } }
            fun palette(): Set<Int> {
                val pixels = ui.onNodeWithTag("art").captureToImage().toPixelMap()
                return buildSet {
                    for (y in 0 until pixels.height step 5) for (x in 0 until pixels.width step 5)
                        add(pixels[x, y].toArgb())
                }
            }
            for (small in listOf(true, false)) {
                ui.runOnIdle { thumbnail.value = small; source.value = "custom:test" to png.name }
                ui.waitUntil(5000) { Color.MAGENTA in palette() }
                ui.runOnIdle { source.value = "builtin:gentle_march" to "" }
                ui.waitUntil(5000) { palette().size > 40 }
                ui.runOnIdle { overrides.value = mapOf("builtin:gentle_march" to png.name) }
                ui.waitUntil(5000) { Color.MAGENTA in palette() }
                ui.runOnIdle { overrides.value = mapOf("builtin:gentle_march" to bad.name) }
                ui.waitUntil(5000) { palette().size > 40 }
                ui.runOnIdle { overrides.value = mapOf("custom:test" to png.name) }
                ui.runOnIdle { source.value = "custom:test" to bad.name }
                ui.waitUntil(5000) { Color.MAGENTA in palette() }
                ui.runOnIdle { overrides.value = emptyMap() }
                ui.waitUntil(5000) { palette().let { Color.MAGENTA !in it && it.size <= 40 } }
            }
        } finally {
            png.delete()
            bad.delete()
        }
    }
}
