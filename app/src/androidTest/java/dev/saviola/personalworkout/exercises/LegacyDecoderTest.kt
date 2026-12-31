package dev.saviola.personalworkout.exercises

import android.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import com.github.penfeizhou.animation.gif.GifDrawable
import com.github.penfeizhou.animation.webp.WebPDrawable
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class LegacyDecoderTest {
    @Test fun decodesBothFramesOfEachFormat() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        for (format in listOf("gif", "webp")) {
            val file = File.createTempFile("decoder-", ".$format", instrumentation.targetContext.cacheDir)
            try {
                instrumentation.context.assets.open("artwork/red-blue-loop.$format").use { input ->
                    file.outputStream().use { input.copyTo(it) }
                }
                val drawable = if (format == "gif") GifDrawable.fromFile(file.path) else WebPDrawable.fromFile(file.path)
                for ((index, color) in listOf(0 to Color.RED, 1 to Color.BLUE)) {
                    val bitmap = checkNotNull(drawable.frameSeqDecoder.getFrameBitmap(index))
                    try {
                        assertEquals("$format frame $index", color, bitmap.getPixel(1, 1))
                    } finally {
                        bitmap.recycle()
                    }
                }
            } finally {
                file.delete()
            }
        }
    }
}
