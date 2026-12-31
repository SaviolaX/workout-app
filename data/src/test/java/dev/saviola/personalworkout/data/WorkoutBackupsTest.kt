package dev.saviola.personalworkout.data

import android.graphics.Bitmap
import dev.saviola.personalworkout.domain.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorkoutBackupsTest {
    private val context = RuntimeEnvironment.getApplication()
    private val db = WorkoutDatabase.open(context)
    private val store = LocalWorkouts(db)
    private val images = ExerciseImages(context)
    private val custom = ExerciseDefinition("custom:one", "Жим", "Instructions", "strength", "bar",
        false, false, true, null)
    private val builtin = custom.copy(id = "builtin:squat", name = "squat")
    private val backups = WorkoutBackups(context, store, listOf(builtin))
    private val program = WorkoutProgram(ProgramDetails("p", "Routine", 30, 2, 1, 2), listOf(
        ProgramEntry("item", custom.id, WorkMode.Repetitions, 5, 2, 60, 2.5, "My note"),
        ProgramEntry("other", builtin.id, WorkMode.Repetitions, 8, 1, 0)))
    private val session = SessionRecord(SessionDetails("s", "deleted", "Old program", 0, 5000,
        "1969-12-31", "America/New_York", SessionStatus.Interrupted), listOf(
        PerformedStep("gone", "custom:deleted", "Old exercise", 1, 1, WorkMode.Repetitions, 10,
            StepStatus.Completed, 100, 3, null, null)))
    private val empty = BackupRecords(emptyList(), emptyList(), emptyList())

    @After fun close() = db.close()

    @Test fun gifOriginalAndReplacementSurviveRoundTripAndBadInputs() = runBlocking {
        verifyFormat("gif") { loop ->
            listOf(loop.clone().apply { this[lastIndex - 4] = 0xff.toByte() }, loop.clone().apply { this[7] = 5 })
        }
    }

    @Test fun webpOriginalAndReplacementSurviveRoundTripAndBadInputs() = runBlocking {
        verifyFormat("webp") { loop ->
            // Break only the second frame's VP8L signature, then independently exceed the canvas limit.
            listOf(loop.clone().apply { this[124] = 0 }, loop.clone().apply { this[25] = 5 })
        }
    }

    private suspend fun verifyFormat(extension: String, malformed: (ByteArray) -> List<ByteArray>) {
        fun fixture(name: String) = javaClass.getResourceAsStream("/$name")!!.use { it.readBytes() }
        val still = fixture("red-still.$extension")
        val loop = fixture("red-blue-loop.$extension")
        val uri = android.net.Uri.parse("content://picker/no-extension")
        val resolver = org.robolectric.Shadows.shadowOf(context.contentResolver)
        resolver.registerInputStreamSupplier(uri) { still.inputStream() }
        val original = images.import(uri)
        store.saveExercise(custom.copy(media = original))
        resolver.registerInputStreamSupplier(uri) { loop.inputStream() }
        val draft = images.stage(uri)
        assertEquals(2, images.readDraft(draft)?.width)
        store.replaceArtwork(custom.id, null, draft, images)
        val saved = store.artworkOverrides.first().getValue(custom.id)
        val exportBytes = export()
        val preview = backups.preview { exportBytes.inputStream() }
        assertArrayEquals(still, preview.media[original])
        assertArrayEquals(loop, preview.media[saved])
        val records = ByteArrayOutputStream().apply { BackupCodec.write(preview.records, this) }.toByteArray()
        for (bad in listOf(loop.copyOf(loop.size - 1)) + malformed(loop)) {
            resolver.registerInputStreamSupplier(uri) { bad.inputStream() }
            assertTrue(runCatching { images.stage(uri) }.exceptionOrNull() is java.io.IOException)
            val zip = archive("records.bin" to records, "images/$original" to still, "images/$saved" to bad)
            assertTrue(runCatching { backups.preview { zip.inputStream() } }.isFailure)
            assertEquals(saved, store.artworkOverrides.first()[custom.id])
        }
        val disguised = archive("records.bin" to records, "images/$original" to still,
            "images/$saved" to fixture(if (extension == "gif") "red-still.webp" else "red-still.gif"))
        assertTrue(runCatching { backups.preview { disguised.inputStream() } }.isFailure)
        backups.restore(preview)
        val restoredOriginal = store.exercises().single { it.id == custom.id }.media!!
        val override = db.workouts().artwork().single()
        assertEquals("image/$extension", override.mimeType)
        assertTrue(restoredOriginal.endsWith(".$extension") && override.fileKey.endsWith(".$extension"))
        assertArrayEquals(still, images.file(restoredOriginal)!!.readBytes())
        assertArrayEquals(loop, images.file(override.fileKey)!!.readBytes())
    }

    @Test fun replacementBudgetIncludesRecordsAndCountsSharedMediaOnce() = runBlocking {
        val png = ByteArrayOutputStream().apply {
            Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, this)
        }.toByteArray()
        val uri = android.net.Uri.parse("content://picker/budget")
        org.robolectric.Shadows.shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { png.inputStream() }
        val keys = List(4) { index ->
            val key = images.restore(png)
            store.saveExercise(custom.copy(id = "custom:$index", media = key))
            java.io.RandomAccessFile(images.file(key)!!, "rw").use { it.setLength(8L * 1024 * 1024) }
            key
        }
        store.saveExercise(custom.copy(media = keys.first()))
        store.saveExercise(builtin)
        db.workouts().putArtwork(ArtworkOverride(builtin.id, keys.first(), "image/png"))
        val draft = images.stage(uri)
        val directory = images.file(keys.first())!!.parentFile!!
        // Leave room for the new image but not records.bin.
        java.io.RandomAccessFile(images.file(keys.last())!!, "rw").use { it.setLength(it.length() - png.size) }
        assertTrue(runCatching { store.replaceArtwork(builtin.id, keys.first(), draft, images) }
            .exceptionOrNull() is ArtworkBackupLimitException)
        assertEquals(keys.toSet(), directory.list()!!.toSet())
        assertEquals(keys.first(), store.artworkOverrides.first()[builtin.id])
        images.file(keys.last())!!.writeBytes(png)
        store.replaceArtwork(builtin.id, keys.first(), draft, images)
        assertTrue(images.file(keys.first())!!.exists())
        assertNotEquals(keys.first(), store.artworkOverrides.first()[builtin.id])
    }

    @Test fun stagedReplacementCommitsOnceAndStaleSaveRollsBack() = runBlocking {
        val uri = android.net.Uri.parse("content://picker/photo")
        val bytes = ByteArrayOutputStream().apply {
            Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, this)
        }.toByteArray()
        org.robolectric.Shadows.shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { bytes.inputStream() }
        val original = images.restore(bytes)
        store.saveExercise(custom.copy(media = original))
        store.saveExercise(builtin)
        val directory = images.file(original)!!.parentFile!!
        for (exercise in listOf(custom, builtin)) {
            val first = images.stage(uri)
            store.replaceArtwork(exercise.id, null, first, images)
            assertNull(images.readDraft(first))
            val saved = store.artworkOverrides.first().getValue(exercise.id)
            val second = images.stage(uri)
            val files = directory.list()!!.toSet()
            assertTrue(runCatching { store.replaceArtwork(exercise.id, null, second, images) }.exceptionOrNull() is ExerciseChangedException)
            assertEquals(files, directory.list()!!.toSet())
            assertNotNull(images.readDraft(second))
            store.replaceArtwork(exercise.id, saved, second, images)
            assertFalse(images.file(saved)!!.exists())
            val replacement = store.artworkOverrides.first().getValue(exercise.id)
            assertEquals(8, images.read(replacement)?.width)
            store.resetArtwork(exercise.id, replacement, images)
            assertEquals(setOf(original), directory.list()!!.toSet())
        }
        assertArrayEquals(bytes, images.file(original)!!.readBytes())
    }

    @Test fun resetOnlyRemovesTheExpectedUnreferencedReplacement() = runBlocking {
        val original = images.restore(byteArrayOf(1))
        val shared = images.restore(byteArrayOf(2))
        store.saveExercise(builtin)
        store.saveExercise(custom.copy(media = original))
        val dao = db.workouts()
        dao.putArtwork(ArtworkOverride(custom.id, shared, "image/png"))
        dao.putArtwork(ArtworkOverride(builtin.id, shared, "image/png"))
        assertTrue(runCatching { store.resetArtwork(custom.id, original, images) }.exceptionOrNull() is ExerciseChangedException)
        store.resetArtwork(custom.id, shared, images)
        assertTrue(images.file(shared)!!.exists())
        store.resetArtwork(builtin.id, shared, images)
        assertFalse(images.file(shared)!!.exists())
        dao.putArtwork(ArtworkOverride(builtin.id, original, "image/png"))
        store.resetArtwork(builtin.id, original, images)
        assertTrue(images.file(original)!!.exists())
        assertTrue(store.artworkOverrides.first().isEmpty())
    }

    private suspend fun export(): ByteArray {
        val stream = ByteArrayOutputStream()
        backups.export { stream }
        return stream.toByteArray()
    }

    private fun recordBytes(data: BackupRecords) = ByteArrayOutputStream().apply {
        BackupCodec.write(data, this, version = 1)
    }.toByteArray()

    private fun archive(vararg entries: Pair<String, ByteArray>) = ByteArrayOutputStream().apply {
        ZipOutputStream(this).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
            }
        }
    }.toByteArray()

    @Test fun roundTripRestoresOrderArchivedReferencesHistoryAndPrivateImage() = runBlocking {
        val emptyArchive = export()
        val png = ByteArrayOutputStream().apply {
            Bitmap.createBitmap(4, 5, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, this)
        }.toByteArray()
        val originalKey = images.restore(png)
        store.saveExercise(builtin)
        store.saveExercise(custom.copy(media = originalKey))
        store.saveProgram(program)
        store.saveProgram(program.copy(details = program.details.copy(id = "new"), entries = emptyList()))
        store.saveExercise(custom.copy(media = originalKey, archived = true))
        val planned = session.copy(details = session.details.copy(plannedSets = 6))
        store.recordSession(planned)
        db.workouts().putArtwork(ArtworkOverride(builtin.id, originalKey, "image/png"))
        store.loadBundledCatalog(listOf(builtin))
        val bytes = export()
        backups.restore(backups.preview { emptyArchive.inputStream() })
        assertTrue(store.programs().isEmpty())
        assertNull(images.read(originalKey))
        val preview = backups.preview { bytes.inputStream() }
        assertEquals(listOf(2, 1, 1, 1), listOf(preview.programs, preview.exercises, preview.sessions, preview.images))
        assertNull(store.session("s"))
        backups.restore(preview)
        assertEquals(listOf("p", "new"), store.programs().map { it.id })
        assertEquals(program, store.program("p"))
        assertEquals(planned, store.session("s"))
        val restored = store.exercises().single { it.id == custom.id }
        assertEquals(custom.copy(archived = true), restored.copy(media = null))
        assertNotEquals(originalKey, restored.media)
        val restoredKey = requireNotNull(restored.media)
        assertArrayEquals(png, images.file(restoredKey)!!.readBytes())
        assertEquals(ArtworkOverride(builtin.id, restoredKey, "image/png"), db.workouts().artwork().single())
        assertEquals(mapOf(builtin.id to restoredKey), store.artworkOverrides.first())
        val v1 = archive("records.bin" to recordBytes(empty.copy(exercises = listOf(custom.copy(media = originalKey)))),
            "images/$originalKey" to png)
        backups.restore(backups.preview { v1.inputStream() })
        assertTrue(db.workouts().artwork().isEmpty())
        assertTrue(store.artworkOverrides.first().isEmpty())
        assertNull(images.read(restoredKey))
        assertArrayEquals(png, images.file(store.exercises().single { it.id == custom.id }.media!!)!!.readBytes())
    }

    @Test fun lateInsertFailureRollsBackAndActiveCheckpointPreventsReplacement() = runBlocking {
        store.recordSession(session)
        val preview = backups.preview { archive("records.bin" to recordBytes(empty.copy(sessions = listOf(
            session.copy(details = session.details.copy(id = "new")))))).inputStream() }
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER fail_restore BEFORE INSERT ON sessions " +
            "BEGIN SELECT RAISE(ABORT, 'fixture'); END")
        assertTrue(runCatching { backups.restore(preview) }.isFailure)
        assertEquals(session, store.session("s"))
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER fail_restore")
        store.startWorkout(ActiveWorkout("active", program, emptyMap(), PlayerState(Phase.RepWork), 0), java.time.ZoneId.of("UTC"))
        assertTrue(runCatching { backups.restore(preview) }.isFailure)
        assertEquals(session, store.session("s"))
        assertEquals("active", store.activeWorkout()?.id)
    }

    @Test fun refusesInvalidFilesBeforeAnyChange() = runBlocking {
        store.recordSession(session)
        val valid = export()
        val futureVersion = recordBytes(empty).also { it[7] = 3 }
        val oversizedString = ByteArrayOutputStream().apply {
            DataOutputStream(this).apply { writeInt(0x5057424B); writeInt(1); writeInt(1); writeInt(Int.MAX_VALUE) }
        }.toByteArray()
        val key = "01234567-1234-1234-1234-0123456789ab.png"
        val media = recordBytes(empty.copy(exercises = listOf(custom.copy(media = key))))
        val invalid = listOf(
            byteArrayOf(1, 2), valid.copyOf(valid.size / 2),
            archive("records.bin" to futureVersion), archive("records.bin" to oversizedString),
            archive("records.bin" to recordBytes(empty.copy(exercises = listOf(custom, custom)))),
            archive("records.bin" to recordBytes(empty.copy(programs = listOf(program)))),
            archive("records.bin" to media), archive("records.bin" to media, "images/$key" to byteArrayOf(1)),
            archive("records.bin" to recordBytes(empty), "images/../other" to byteArrayOf(1)),
            archive("records.bin" to ByteArray(8 * 1024 * 1024 + 1)),
        )
        for ((index, bytes) in invalid.withIndex()) {
            assertTrue("Fixture $index", runCatching { backups.preview { bytes.inputStream() } }.isFailure)
        }
        assertEquals(session, store.session("s"))
        val incompatible = empty.copy(overrides = listOf(ArtworkOverride("builtin:gone", key, "image/png")))
        val incompatibleBytes = ByteArrayOutputStream().apply { BackupCodec.write(incompatible, this) }.toByteArray()
        assertTrue(runCatching { backups.preview { archive("records.bin" to incompatibleBytes).inputStream() } }
            .exceptionOrNull() is MissingBundledArtwork)
    }
}
