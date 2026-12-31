package dev.saviola.personalworkout.exercises

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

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
