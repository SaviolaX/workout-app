package dev.saviola.personalworkout.data

import android.graphics.BitmapFactory
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.IOException

class GifDimensionsExceededException : IOException("GIF exceeds 1024 pixels per side")

/** Validate every frame without allocating a canvas per frame or expanding LZW strings. */
internal object GifArtwork {
    fun validate(bytes: ByteArray) {
        val input = DataInputStream(ByteArrayInputStream(bytes))
        val signature = ByteArray(6).also(input::readFully).toString(Charsets.US_ASCII)
        valid(signature == "GIF87a" || signature == "GIF89a")
        val width = input.word()
        val height = input.word()
        if (maxOf(width, height) > 1024) throw GifDimensionsExceededException()
        valid(width > 0 && height > 0)
        val flags = input.readUnsignedByte()
        input.skipExactly(2)
        val globalColors = input.palette(flags)
        var hasFrame = false
        val lengths = IntArray(4096)
        while (true) {
            when (input.readUnsignedByte()) {
                0x21 -> {
                    val label = input.readUnsignedByte()
                    if (label == 0xf9) {
                        valid(input.readUnsignedByte() == 4)
                        input.skipExactly(4)
                        valid(input.readUnsignedByte() == 0)
                    } else {
                        var size = input.readUnsignedByte()
                        while (size != 0) {
                            input.skipExactly(size)
                            size = input.readUnsignedByte()
                        }
                    }
                }
                0x2c -> {
                    val left = input.word()
                    val top = input.word()
                    val w = input.word()
                    val h = input.word()
                    valid(w > 0 && h > 0 && left + w <= width && top + h <= height)
                    val localColors = input.palette(input.readUnsignedByte())
                    validatePixels(input, w * h, localColors.takeIf { it > 0 } ?: globalColors, lengths)
                    hasFrame = true
                }
                0x3b -> break
                else -> throw IOException("Invalid GIF block")
            }
        }
        valid(hasFrame && input.available() == 0)
        val poster = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IOException("Unreadable GIF")
        try {
            valid(poster.width == width && poster.height == height)
        } finally {
            poster.recycle()
        }
    }

    private fun validatePixels(input: DataInputStream, pixels: Int, colors: Int, lengths: IntArray) {
        val minimum = input.readUnsignedByte()
        valid(minimum in 2..8 && colors > 0)
        val clear = 1 shl minimum
        val end = clear + 1
        var next = end + 1
        var width = minimum + 1
        var previousLength = 0
        var produced = 0
        var remaining = 0
        var buffer = 0
        var bits = 0
        while (true) {
            while (bits < width) {
                if (remaining == 0) remaining = input.readUnsignedByte()
                valid(remaining > 0)
                buffer = buffer or (input.readUnsignedByte() shl bits)
                bits += 8
                remaining--
            }
            val code = buffer and ((1 shl width) - 1)
            bits -= width
            buffer = buffer ushr width
            when (code) {
                clear -> {
                    next = end + 1
                    width = minimum + 1
                    previousLength = 0
                }
                end -> {
                    valid(produced == pixels && remaining == 0 && input.readUnsignedByte() == 0)
                    return
                }
                else -> {
                    val length = when {
                        code < clear && code < colors -> 1
                        code in (end + 1) until next -> lengths[code]
                        code == next && previousLength > 0 -> previousLength + 1
                        else -> throw IOException("Invalid GIF code")
                    }
                    produced += length
                    valid(produced <= pixels)
                    if (previousLength > 0 && next < lengths.size) {
                        lengths[next++] = previousLength + 1
                        if (next == 1 shl width && width < 12) width++
                    }
                    previousLength = length
                }
            }
        }
    }

    private fun DataInputStream.word() = readUnsignedByte() or (readUnsignedByte() shl 8)

    private fun DataInputStream.palette(flags: Int): Int {
        if (flags and 0x80 == 0) return 0
        val colors = 2 shl (flags and 7)
        skipExactly(colors * 3)
        return colors
    }

    private fun DataInputStream.skipExactly(count: Int) = valid(skipBytes(count) == count)

    private fun valid(condition: Boolean) {
        if (!condition) throw IOException("Invalid GIF")
    }
}
