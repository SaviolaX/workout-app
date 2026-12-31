package dev.saviola.personalworkout.data

import android.graphics.BitmapFactory
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WebpDimensionsExceededException : IOException("WebP exceeds 1024 pixels per side")

/** Check the RIFF boundaries and decode one bounded image at a time, including later frames. */
internal class WebpArtwork(private val bytes: ByteArray) {
    private fun tag(offset: Int) = String(bytes, offset, 4, Charsets.US_ASCII)
    private fun byte(offset: Int) = bytes[offset].toInt() and 255
    private fun uint24(offset: Int) = byte(offset) or (byte(offset + 1) shl 8) or (byte(offset + 2) shl 16)
    private fun size(offset: Int) = uint24(offset) or (byte(offset + 3) shl 24)

    fun validate() {
        valid(bytes.size >= 20 && tag(0) == "RIFF" && tag(8) == "WEBP" && size(4) == bytes.size - 8)
        var width = 0
        var height = 0
        var animation = false
        var header = false
        var still = false
        var frames = 0
        chunks(12, bytes.size) { type, data, length ->
            when (type) {
                "VP8X" -> {
                    valid(data == 20 && length == 10)
                    width = uint24(data + 4) + 1
                    height = uint24(data + 7) + 1
                    dimensions(width, height)
                    animation = byte(data) and 2 != 0
                }
                "ANIM" -> {
                    valid(animation && !header && length == 6)
                    header = true
                }
                "ANMF" -> {
                    valid(header && length >= 24)
                    val w = uint24(data + 6) + 1
                    val h = uint24(data + 9) + 1
                    valid(uint24(data) * 2 + w <= width && uint24(data + 3) * 2 + h <= height)
                    validateFrame(data + 16, data + length, w, h)
                    frames++
                }
                "VP8 ", "VP8L" -> {
                    valid(!animation && !still)
                    still = true
                }
            }
        }
        valid(if (animation) frames > 0 else still)
        decode(bytes, width, height)
    }

    private fun validateFrame(start: Int, end: Int, width: Int, height: Int) {
        var image = false
        var alpha = false
        chunks(start, end) { type, _, length ->
            when (type) {
                "ALPH" -> {
                    valid(!image && !alpha && length > 0)
                    alpha = true
                }
                "VP8 ", "VP8L" -> {
                    valid(!image && !(type == "VP8L" && alpha))
                    image = true
                }
            }
        }
        valid(image)
        // Android's still decoder takes a standalone WebP. ALPH requires an extended canvas header.
        val frame = ByteBuffer.allocate(12 + (if (alpha) 18 else 0) + end - start).order(ByteOrder.LITTLE_ENDIAN)
        frame.put("RIFF".toByteArray()).putInt(frame.capacity() - 8).put("WEBP".toByteArray())
        if (alpha) {
            frame.put("VP8X".toByteArray()).putInt(10).putInt(0x10)
            for (dimension in listOf(width - 1, height - 1)) {
                frame.putShort(dimension.toShort()).put(0)
            }
        }
        frame.put(bytes, start, end - start)
        decode(frame.array(), width, height)
    }

    private fun decode(image: ByteArray, width: Int, height: Int) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(image, 0, image.size, bounds)
        valid(bounds.outMimeType == "image/webp")
        dimensions(bounds.outWidth, bounds.outHeight)
        valid(width == 0 || (bounds.outWidth == width && bounds.outHeight == height))
        val bitmap = BitmapFactory.decodeByteArray(image, 0, image.size) ?: throw IOException("Unreadable WebP")
        bitmap.recycle()
    }

    private inline fun chunks(start: Int, end: Int, visit: (String, Int, Int) -> Unit) {
        var offset = start
        while (offset < end) {
            valid(end - offset >= 8)
            val data = offset + 8
            val length = size(offset + 4)
            valid(length in 0..(end - data))
            visit(tag(offset), data, length)
            offset = data + length
            if (length % 2 != 0) {
                valid(offset < end && byte(offset) == 0)
                offset++
            }
        }
    }

    private fun dimensions(width: Int, height: Int) {
        if (maxOf(width, height) > 1024) throw WebpDimensionsExceededException()
        valid(width > 0 && height > 0)
    }

    private fun valid(condition: Boolean) {
        if (!condition) throw IOException("Invalid WebP")
    }
}
