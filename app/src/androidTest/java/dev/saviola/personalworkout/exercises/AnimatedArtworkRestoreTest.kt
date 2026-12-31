package dev.saviola.personalworkout.exercises

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.Animatable
import android.view.ViewGroup
import android.widget.ImageView
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.view.descendants
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import dev.saviola.personalworkout.MainActivity
import dev.saviola.personalworkout.WorkoutApplication
import dev.saviola.personalworkout.data.ExerciseImages
import dev.saviola.personalworkout.data.WorkoutBackups
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Invoke the two methods separately, force-stopping the isolated app between runs. */
class AnimatedArtworkRestoreTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as WorkoutApplication
    private val store = app.workouts
    private val images = ExerciseImages(app)
    private val formats = listOf("gif", "webp")
    private fun fixture(format: String) = instrumentation.context.assets
        .open("artwork/red-blue-loop.$format").use { it.readBytes() }

    private suspend fun replace(id: String, format: String, bytes: ByteArray) {
        val source = File.createTempFile("transfer-", ".$format", File(app.cacheDir, "updates").apply { mkdirs() })
        try {
            source.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.updates", source)
            store.replaceArtwork(id, store.artworkOverrides.first()[id], images.stage(uri), images)
        } finally {
            source.delete()
        }
    }

    @Test fun exportRemoveAndRestore() = runBlocking {
        assumeTrue(app.packageName.endsWith(".motionrestore.testbuild"))
        app.loadCatalog(app.resources)
        val backups = WorkoutBackups(app, store, catalog.map { it.definition(app.resources) })
        val archive = File(app.cacheDir, "motion.zip")
        try {
            val keys = formats.mapIndexed { index, format ->
                val id = catalog[index].id
                replace(id, format, fixture(format))
                id to store.artworkOverrides.first().getValue(id)
            }
            backups.export { archive.outputStream() }
            for ((id, key) in keys) {
                store.resetArtwork(id, key, images)
                assertNull(images.read(key))
            }
            backups.restore(backups.preview { archive.inputStream() })
            for ((id, key) in keys) assertNotEquals(key, store.artworkOverrides.first().getValue(id))
        } finally {
            archive.delete()
        }
    }

    @Test fun reopenedAnimationsResumeAndCanBeReplacedWithJpeg() = runBlocking {
        assumeTrue(app.packageName.endsWith(".motionrestore.testbuild"))
        val overrides = mutableStateOf(store.artworkOverrides.first())
        val selected = mutableStateOf(catalog.first().id)
        val scenario = ui.activityRule.scenario
        scenario.onActivity { it.setContent {
            CompositionLocalProvider(LocalArtworkOverrides provides overrides.value) {
                Box(Modifier.size(180.dp).testTag("motion")) { ExercisePicture(null, selected.value) }
            }
        } }
        fun pixel(): Int {
            val pixels = ui.onNodeWithTag("motion").captureToImage().toPixelMap()
            return pixels[pixels.width / 2, pixels.height / 3].toArgb()
        }
        fun checkFrames() {
            for (color in listOf(Color.BLUE, Color.RED)) ui.waitUntil(5000) { pixel() == color }
        }
        val jpeg = java.io.ByteArrayOutputStream().use { stream ->
            val bitmap = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.WHITE)
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 100, stream))
            bitmap.recycle()
            stream.toByteArray()
        }
        for ((index, format) in formats.withIndex()) {
            val id = catalog[index].id
            val key = overrides.value.getValue(id)
            assertArrayEquals(fixture(format), File(app.filesDir, "exercise-images/$key").readBytes())
            ui.runOnIdle { selected.value = id }
            checkFrames()
            val view = ui.runOnIdle {
                ui.activity.findViewById<ViewGroup>(android.R.id.content).descendants
                    .filterIsInstance<ImageView>().single { it.drawable is Animatable }
            }
            val animation = view.drawable as Animatable
            scenario.moveToState(Lifecycle.State.CREATED)
            instrumentation.runOnMainSync {
                assertFalse("background decoder is running", animation.isRunning)
                assertNotSame(animation, view.drawable)
            }
            scenario.moveToState(Lifecycle.State.RESUMED)
            checkFrames()
            replace(id, "jpg", jpeg)
            val updated = store.artworkOverrides.first()
            ui.runOnIdle { overrides.value = updated }
            ui.waitUntil(5000) { pixel() == Color.WHITE }
            assertNull(images.read(key))
        }
    }
}
