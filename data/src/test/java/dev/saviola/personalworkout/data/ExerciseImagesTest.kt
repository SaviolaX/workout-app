package dev.saviola.personalworkout.data

import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExerciseImagesTest {
    private val context = RuntimeEnvironment.getApplication()
    private val images = ExerciseImages(context)
    private val uri = Uri.parse("content://picker/photo")
    private val resolver = shadowOf(context.contentResolver)

    @Test fun copySurvivesUnavailableOriginalAndRemovalUsesFallback() = runBlocking {
        val bytes = ByteArrayOutputStream().apply {
            Bitmap.createBitmap(1600, 320, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, this)
        }.toByteArray()
        resolver.registerInputStreamSupplier(uri) { bytes.inputStream() }
        val key = images.import(uri)
        resolver.registerInputStreamSupplier(uri) { throw FileNotFoundException() }
        assertTrue(runCatching { images.import(uri) }.exceptionOrNull() is IOException)
        assertEquals(800, images.read(key)?.width)
        images.remove(key)
        assertNull(images.read(key))
        assertNull(images.read("../workouts.db"))
    }

    @Test fun corruptAndOversizedInputRejected() = runBlocking {
        resolver.registerInputStreamSupplier(uri) { byteArrayOf(1, 2).inputStream() }
        assertEquals(IOException::class.java, runCatching { images.import(uri) }.exceptionOrNull()?.javaClass)
        resolver.registerInputStreamSupplier(uri) { ByteArray(8 * 1024 * 1024 + 1).inputStream() }
        assertTrue(runCatching { images.import(uri) }.exceptionOrNull() is ImageFileTooLargeException)
        val wide = ByteArrayOutputStream().apply {
            Bitmap.createBitmap(16385, 1, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, this)
        }.toByteArray()
        resolver.registerInputStreamSupplier(uri) { wide.inputStream() }
        assertTrue(runCatching { images.stage(uri) }.exceptionOrNull() is ImageDimensionsExceededException)
    }
}
