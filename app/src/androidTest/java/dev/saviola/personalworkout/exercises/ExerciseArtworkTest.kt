package dev.saviola.personalworkout.exercises

import android.graphics.Bitmap
import android.graphics.Color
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
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class ExerciseArtworkTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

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
