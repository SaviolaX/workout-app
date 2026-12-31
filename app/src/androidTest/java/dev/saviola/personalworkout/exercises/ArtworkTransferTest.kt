package dev.saviola.personalworkout.exercises

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Color
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import dev.saviola.personalworkout.WorkoutApplication
import dev.saviola.personalworkout.data.ExerciseImages
import dev.saviola.personalworkout.data.WorkoutBackups
import dev.saviola.personalworkout.domain.ExerciseDefinition
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Run on separate, disposable API 30 installations; transfer only the ZIP between them. */
class ArtworkTransferTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as WorkoutApplication
    private val images = ExerciseImages(app)
    private val store = app.workouts
    private val bundled = catalog.map { it.definition(app.resources) }
    private val backups = WorkoutBackups(app, store, bundled)
    private val archive = File(app.cacheDir, "artwork-transfer.zip")
    private val custom = ExerciseDefinition("custom:transfer", "Transfer", "Cue", "strength", "bodyweight", false, true, true, null)
    private val ids = listOf(bundled.first().id, custom.id)

    private suspend fun importColor(color: Int, draft: Boolean): String {
        val resolver = app.contentResolver
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "workout-transfer.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        }))
        try {
            val bitmap = Bitmap.createBitmap(9, 9, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(color)
            checkNotNull(resolver.openOutputStream(uri)).use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            bitmap.recycle()
            return if (draft) images.stage(uri) else images.import(uri)
        } finally {
            assertEquals(1, resolver.delete(uri, null, null))
        }
    }

    @Test fun exportAfterTwoReplacements() = runBlocking {
        assumeTrue(app.packageName.endsWith(".artsource.testbuild"))
        app.loadCatalog(app.resources)
        check(store.exercises().none { it.id == custom.id })
        store.saveExercise(custom.copy(media = importColor(Color.RED, draft = false)))
        for (color in listOf(Color.GREEN, Color.BLUE)) {
            for (id in ids) {
                store.replaceArtwork(id, store.artworkOverrides.first()[id], importColor(color, draft = true), images)
                val key = store.artworkOverrides.first().getValue(id)
                assertEquals(color, images.read(key)!!.getPixel(0, 0))
            }
        }
        app.loadCatalog(app.resources)
        backups.export { archive.outputStream() }
    }

    @Test fun restoreOnFreshInstall() = runBlocking {
        assumeTrue(app.packageName.endsWith(".artrestore.testbuild"))
        app.loadCatalog(app.resources)
        check(store.exercises().none { it.id == custom.id } && store.artworkOverrides.first().isEmpty())
        val preview = backups.preview { archive.inputStream() }
        assertEquals(3, preview.images)
        backups.restore(preview)
    }

    @Test fun reopenedInstallCanResetBothToOriginals() = runBlocking {
        assumeTrue(app.packageName.endsWith(".artrestore.testbuild"))
        app.loadCatalog(app.resources)
        for (id in ids) {
            val key = store.artworkOverrides.first().getValue(id)
            assertEquals(Color.BLUE, images.read(key)!!.getPixel(0, 0))
            store.resetArtwork(id, key, images)
            assertNull(images.read(key))
        }
        val original = store.exercises().single { it.id == custom.id }.media!!
        assertEquals(Color.RED, images.read(original)!!.getPixel(0, 0))
        assertTrue(store.artworkOverrides.first().isEmpty())
        assertEquals(listOf(ArtworkSource.Bundled(catalog.first().picture)), artworkSources(ids.first(), null))
    }
}
