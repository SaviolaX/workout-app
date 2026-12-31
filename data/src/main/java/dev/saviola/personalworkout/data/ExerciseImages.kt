package dev.saviola.personalworkout.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

class ImageFileTooLargeException : IOException("Image exceeds 8 MiB")
class ImageDimensionsExceededException : IOException("Image exceeds the still image dimension limit")

/** Only generated filenames are stored in Room. No URI grant is needed after import. */
class ExerciseImages(private val context: Context) {
    private val directory get() = File(context.filesDir, "exercise-images")
    internal fun file(key: String) = key.takeIf { filename.matches(it) }?.let { File(directory, it) }

    internal fun restore(bytes: ByteArray, extension: String = "png"): String =
        writeBytes(directory, bytes, extension)

    private fun writeBytes(destination: File, bytes: ByteArray, extension: String): String {
        require(extension in setOf("png", "gif", "webp"))
        destination.mkdirs()
        val target = File(destination, "${UUID.randomUUID()}.$extension")
        try {
            target.outputStream().use { it.write(bytes); it.fd.sync() }
        } catch (e: IOException) {
            target.delete()
            throw e
        }
        return target.name
    }

    suspend fun read(key: String): Bitmap? = withContext(Dispatchers.IO) {
        file(key)?.let { BitmapFactory.decodeFile(it.path) }
    }

    private val drafts get() = File(context.cacheDir, "artwork-drafts")

    /** A private decoder source; saved images and drafts never share a directory. */
    fun animationFile(key: String, draft: Boolean): File? {
        if (!filename.matches(key) || key.endsWith(".png")) return null
        return File(if (draft) drafts else directory, key)
    }

    suspend fun stage(uri: Uri): String = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        drafts.listFiles()?.filter { filename.matches(it.name) && it.lastModified() < cutoff }?.forEach { it.delete() }
        writeImage(uri, drafts)
    }

    internal suspend fun copyDraft(key: String): String = withContext(Dispatchers.IO) {
        if (!filename.matches(key)) throw IOException("Invalid draft")
        val source = File(drafts, key)
        if (source.length() !in 1..8L * 1024 * 1024) throw IOException("Missing or invalid draft")
        val bytes = source.readBytes()
        if (source.extension == "gif") GifArtwork.validate(bytes)
        if (source.extension == "webp") WebpArtwork(bytes).validate()
        restore(bytes, source.extension)
    }

    suspend fun readDraft(key: String): Bitmap? = withContext(Dispatchers.IO) {
        if (filename.matches(key)) BitmapFactory.decodeFile(File(drafts, key).path) else null
    }

    suspend fun discardDraft(key: String) = withContext(Dispatchers.IO) {
        if (filename.matches(key)) File(drafts, key).delete()
        Unit
    }

    suspend fun import(uri: Uri): String = writeImage(uri, directory)

    private suspend fun writeImage(uri: Uri, destination: File): String = withContext(Dispatchers.IO) {
        if (uri.scheme != "content" || uri.authority == null) throw IOException("Expected picker URI")
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (output.size() + count > 8 * 1024 * 1024) throw ImageFileTooLargeException()
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } ?: throw IOException("Image unavailable")
        if (bytes.size >= 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP") {
            WebpArtwork(bytes).validate()
            return@withContext writeBytes(destination, bytes, "webp")
        }
        if (bytes.size >= 3 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte()) {
            GifArtwork.validate(bytes)
            return@withContext writeBytes(destination, bytes, "gif")
        }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        if (options.outMimeType !in setOf("image/png", "image/jpeg") ||
            options.outWidth <= 0 || options.outHeight <= 0) throw IOException("Invalid image")
        if (maxOf(options.outWidth, options.outHeight) > 16384) throw ImageDimensionsExceededException()
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 1024) options.inSampleSize *= 2
        val image = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: throw IOException("Invalid image")
        val target = File(destination, "${UUID.randomUUID()}.png")
        try {
            destination.mkdirs()
            target.outputStream().use {
                if (!image.compress(Bitmap.CompressFormat.PNG, 100, it)) throw IOException("Image write failed")
            }
            target.name
        } catch (failure: IOException) {
            target.delete()
            throw failure
        } finally {
            image.recycle()
        }
    }

    suspend fun remove(key: String) = withContext(Dispatchers.IO) {
        file(key)?.delete()
    }

    internal companion object {
        val filename = Regex("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.(?:png|gif|webp)")
        fun mimeType(key: String): String {
            require(filename.matches(key))
            return "image/${key.substringAfterLast('.')}"
        }
    }
}
