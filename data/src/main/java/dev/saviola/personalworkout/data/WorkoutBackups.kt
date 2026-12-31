package dev.saviola.personalworkout.data

import android.content.Context
import android.graphics.BitmapFactory
import dev.saviola.personalworkout.domain.ExerciseDefinition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.*
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class ArtworkBackupLimitException : IOException()

class BackupPreview internal constructor(
    internal val records: BackupRecords,
    internal val media: Map<String, ByteArray>,
) {
    val programs get() = records.programs.size
    val exercises get() = records.exercises.size
    val sessions get() = records.sessions.size
    val images get() = media.size
}

class WorkoutBackups(context: Context, private val store: LocalWorkouts,
    private val bundled: List<ExerciseDefinition>) {
    private val images = ExerciseImages(context)
    private val cache = context.cacheDir

    suspend fun export(destination: () -> OutputStream) = withContext(Dispatchers.IO) {
        val archive = File.createTempFile("workout-export-", ".zip", cache)
        try {
            val records = store.backupRecords()
            ZipOutputStream(archive.outputStream().buffered()).use { zip ->
                zip.putNextEntry(ZipEntry(RECORDS))
                val bounded = LimitedOutput(zip, MAX_RECORD_BYTES)
                BackupCodec.write(records, bounded)
                var total = bounded.written
                for (key in records.mediaKeys) {
                    val file = requireNotNull(images.file(key))
                    zip.putNextEntry(ZipEntry("images/$key"))
                    val image = LimitedOutput(zip, minOf(MAX_IMAGE_BYTES, MAX_TOTAL_BYTES - total))
                    file.inputStream().use { it.copyTo(image) }
                    total += image.written
                }
            }
            // Never replace a selected document with an archive we cannot read back.
            readArchive(archive)
            destination().use { out -> archive.inputStream().use { it.copyTo(out) } }
            Unit
        } finally {
            archive.delete()
        }
    }

    suspend fun preview(source: () -> InputStream): BackupPreview = withContext(Dispatchers.IO) {
        val archive = File.createTempFile("workout-preview-", ".zip", cache)
        try {
            archive.outputStream().use { out -> source().use { it.copyTo(LimitedOutput(out, MAX_FILE_BYTES)) } }
            readArchive(archive)
        } finally {
            archive.delete()
        }
    }

    /** Restore the exact bytes previewed, even if the selected document has since changed. */
    suspend fun restore(preview: BackupPreview) = withContext(Dispatchers.IO + NonCancellable) {
        val newKeys = mutableMapOf<String, String>()
        val oldKeys = try {
            for ((key, bytes) in preview.media) newKeys[key] = images.restore(bytes, key.substringAfterLast('.'))
            val records = preview.records
            val remapped = records.exercises.map { it.copy(media = it.media?.let(newKeys::getValue)) }
            val overrides = records.overrides.map { it.copy(fileKey = newKeys.getValue(it.fileKey)) }
            store.replaceRecords(records.copy(exercises = remapped, overrides = overrides), bundled)
        } catch (failure: Exception) {
            newKeys.values.forEach { images.remove(it) }
            throw failure
        }
        oldKeys.forEach { images.remove(it) }
    }

    private fun readArchive(file: File): BackupPreview {
        require(file.length() in 1..MAX_FILE_BYTES)
        return ZipFile(file).use { zip ->
            require(zip.size() in 1..MAX_IMAGES + 1)
            val names = mutableSetOf<String>()
            val media = mutableMapOf<String, ByteArray>()
            var records: BackupRecords? = null
            var total = 0L
            for (entry in zip.entries()) {
                require(names.add(entry.name))
                val key = entry.name.removePrefix("images/")
                val isRecords = entry.name == RECORDS
                require(isRecords || (entry.name.startsWith("images/") && ExerciseImages.filename.matches(key)))
                val limit = if (isRecords) MAX_RECORD_BYTES else MAX_IMAGE_BYTES
                require(entry.size in 1..limit && total + entry.size <= MAX_TOTAL_BYTES)
                total += entry.size
                val bytes = ByteArray(entry.size.toInt())
                DataInputStream(zip.getInputStream(entry)).use {
                    it.readFully(bytes)
                    require(it.read() == -1 && CRC32().apply { update(bytes) }.value == entry.crc)
                }
                if (isRecords) records = BackupCodec.read(bytes.inputStream())
                else {
                    validateImage(key, bytes)
                    media[key] = bytes
                }
            }
            val data = requireNotNull(records)
            data.validate(bundled)
            require(media.keys == data.mediaKeys)
            BackupPreview(data, media)
        }
    }

    private fun validateImage(key: String, bytes: ByteArray) {
        when (ExerciseImages.mimeType(key)) {
            "image/gif" -> return GifArtwork.validate(bytes)
            "image/webp" -> return WebpArtwork(bytes).validate()
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        // The image importer samples down to at most 1025 px (rounding odd source dimensions).
        require(bounds.outMimeType == "image/png" && bounds.outWidth in 1..1025 && bounds.outHeight in 1..1025)
        requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)).recycle()
    }

    internal companion object {
        private const val RECORDS = "records.bin"
        private const val MAX_RECORD_BYTES = 8L * 1024 * 1024
        private const val MAX_IMAGE_BYTES = 8L * 1024 * 1024
        private const val MAX_TOTAL_BYTES = 32L * 1024 * 1024
        private const val MAX_FILE_BYTES = MAX_TOTAL_BYTES + 1024 * 1024
        private const val MAX_IMAGES = 1024

        fun checkArtworkBudget(records: BackupRecords, images: ExerciseImages) {
            val keys = records.mediaKeys
            if (keys.size > MAX_IMAGES) throw ArtworkBackupLimitException()
            val counter = LimitedOutput(null, MAX_RECORD_BYTES)
            try {
                BackupCodec.write(records, counter)
            } catch (_: IllegalArgumentException) {
                throw ArtworkBackupLimitException()
            }
            var total = counter.written
            for (key in keys) {
                val length = images.file(key)?.length() ?: 0L
                if (length == 0L) throw IOException("Missing artwork")
                total += length
                if (length > MAX_IMAGE_BYTES || total > MAX_TOTAL_BYTES) throw ArtworkBackupLimitException()
            }
        }
    }
}

private class LimitedOutput(private val target: OutputStream?, private val limit: Long) : OutputStream() {
    var written = 0L
        private set

    override fun write(b: Int) {
        require(written < limit)
        target?.write(b)
        written++
    }

    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        require(written + length <= limit)
        target?.write(bytes, offset, length)
        written += length
    }
}
