package dev.saviola.personalworkout.exercises

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import android.content.ContentValues
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import dev.saviola.personalworkout.data.ExerciseImages
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class GifFixtureTest {
    private fun fixture(name: String) = InstrumentationRegistry.getInstrumentation().context.assets
        .open("artwork/$name").use { it.readBytes() }

    @Test fun bothPostersAreRed() {
        for (name in listOf("red-still.gif", "red-blue-loop.gif")) {
            val bytes = fixture(name)
            val bitmap = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
            assertEquals(2, bitmap.width)
            assertEquals(2, bitmap.height)
            assertEquals(Color.RED, bitmap.getPixel(1, 1))
            bitmap.recycle()
        }
    }

    @Test fun localImportRetainsBothGifFilesAfterSourceRemoval() = runBlocking {
        verifyImport("gif")
    }

    @Test fun localImportRetainsBothWebpFilesAfterSourceRemoval() = runBlocking {
        verifyImport("webp")
    }

    private suspend fun verifyImport(extension: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val images = ExerciseImages(context)
        val resolver = context.contentResolver
        for (name in listOf("red-still.$extension", "red-blue-loop.$extension")) {
            val bytes = fixture(name)
            val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/$extension")
            }))
            val key = try {
                checkNotNull(resolver.openOutputStream(uri)).use { it.write(bytes) }
                images.import(uri)
            } finally {
                resolver.delete(uri, null, null)
            }
            try {
                assertArrayEquals(bytes, File(context.filesDir, "exercise-images/$key").readBytes())
                assertEquals(Color.RED, images.read(key)!!.getPixel(1, 1))
            } finally {
                images.remove(key)
            }
        }
    }

    @Suppress("DEPRECATION") // Movie lets this fixture check seek deterministically, including on API 26.
    @Test fun secondFrameIsBlueAfter250Milliseconds() {
        val bytes = fixture("red-blue-loop.gif")
        val movie = checkNotNull(Movie.decodeByteArray(bytes, 0, bytes.size))
        assertEquals(500, movie.duration())
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        for ((time, expected) in listOf(125 to Color.RED, 375 to Color.BLUE, 125 to Color.RED)) {
            bitmap.eraseColor(Color.TRANSPARENT)
            movie.setTime(time)
            movie.draw(canvas, 0f, 0f)
            assertEquals(expected, bitmap.getPixel(1, 1))
        }
        bitmap.recycle()
    }
}
