package com.savedex.app.sprites

/** Full-canvas ARGB frames of a GIF, one per image, with how long each stays on screen. */
internal class GifFrames(
    val width: Int,
    val height: Int,
    val frames: List<IntArray>,
    val delaysMs: IntArray,
) {
    val totalMs: Int get() = delaysMs.sum()

    /** Index of the frame showing [millis] into the looping animation. */
    fun frameAt(millis: Long): Int {
        val total = totalMs
        if (frames.size <= 1 || total <= 0) return 0
        var left = millis.mod(total.toLong()).toInt()
        for (i in delaysMs.indices) {
            if (left < delaysMs[i]) return i
            left -= delaysMs[i]
        }
        return frames.lastIndex
    }
}

/**
 * Small GIF87a/89a decoder: LZW, global and local colour tables, transparency, disposal methods 0 to 3,
 * interlacing and frame delays. Pure Kotlin so it runs in unit tests and below API 28 (no ImageDecoder).
 * Frames are composed on a transparent canvas the size of the logical screen. Returns null for anything malformed.
 */
internal object GifDecoder {
    private const val MAX_PIXELS = 4_000_000
    private const val MAX_FRAMES = 400
    private const val DEFAULT_DELAY_MS = 100

    fun decode(bytes: ByteArray): GifFrames? = try {
        Reader(bytes).read()
    } catch (_: RuntimeException) {
        null
    }

    private class Reader(private val data: ByteArray) {
        private var pos = 0

        private fun u8(): Int {
            if (pos >= data.size) throw IndexOutOfBoundsException()
            return data[pos++].toInt() and 0xFF
        }

        private fun u16(): Int = u8() or (u8() shl 8)

        private fun colourTable(size: Int): IntArray = IntArray(size) {
            val r = u8()
            val g = u8()
            val b = u8()
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        /** Concatenated sub-blocks up to and including the terminator. */
        private fun subBlocks(): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            while (true) {
                val size = u8()
                if (size == 0) break
                if (pos + size > data.size) throw IndexOutOfBoundsException()
                out.write(data, pos, size)
                pos += size
            }
            return out.toByteArray()
        }

        private fun skipSubBlocks() {
            while (true) {
                val size = u8()
                if (size == 0) break
                pos += size
                if (pos > data.size) throw IndexOutOfBoundsException()
            }
        }

        fun read(): GifFrames? {
            if (data.size < 13) return null
            val signature = String(data, 0, 6, Charsets.ISO_8859_1)
            if (signature != "GIF87a" && signature != "GIF89a") return null
            pos = 6
            val width = u16()
            val height = u16()
            if (width <= 0 || height <= 0 || width.toLong() * height > MAX_PIXELS) return null
            val flags = u8()
            u8() // background colour index; the canvas starts transparent like browsers do
            u8() // aspect ratio
            val global = if (flags and 0x80 != 0) colourTable(2 shl (flags and 7)) else null

            val canvas = IntArray(width * height)
            val frames = ArrayList<IntArray>()
            val delays = ArrayList<Int>()
            var delay = DEFAULT_DELAY_MS
            var disposal = 0
            var transparent = -1

            loop@ while (pos < data.size) {
                when (u8()) {
                    0x21 -> {
                        val label = u8()
                        if (label == 0xF9) {
                            val blockSize = u8()
                            val packed = u8()
                            val centis = u16()
                            val index = u8()
                            pos += blockSize - 4
                            u8() // block terminator
                            disposal = packed shr 2 and 7
                            transparent = if (packed and 1 != 0) index else -1
                            delay = if (centis <= 1) DEFAULT_DELAY_MS else centis * 10
                        } else {
                            skipSubBlocks()
                        }
                    }
                    0x2C -> {
                        if (frames.size >= MAX_FRAMES) return null
                        val left = u16()
                        val top = u16()
                        val w = u16()
                        val h = u16()
                        val imageFlags = u8()
                        val table = if (imageFlags and 0x80 != 0) colourTable(2 shl (imageFlags and 7)) else global
                        val interlaced = imageFlags and 0x40 != 0
                        val minCode = u8()
                        val compressed = subBlocks()
                        if (table == null || w <= 0 || h <= 0 || minCode !in 1..11) return null
                        val indices = lzw(compressed, minCode, w * h)

                        val saved = if (disposal == 3) canvas.copyOf() else null
                        for (row in 0 until h) {
                            val y = top + rowOf(row, h, interlaced)
                            if (y >= height) continue
                            for (column in 0 until w) {
                                val x = left + column
                                if (x >= width) break
                                val index = indices[row * w + column].toInt() and 0xFF
                                if (index == transparent || index >= table.size) continue
                                canvas[y * width + x] = table[index]
                            }
                        }
                        frames.add(canvas.copyOf())
                        delays.add(delay)
                        when (disposal) {
                            2 -> for (y in top until minOf(top + h, height)) {
                                for (x in left until minOf(left + w, width)) canvas[y * width + x] = 0
                            }
                            3 -> saved?.copyInto(canvas)
                        }
                        disposal = 0
                        transparent = -1
                        delay = DEFAULT_DELAY_MS
                    }
                    0x3B -> break@loop
                    else -> return null
                }
            }
            if (frames.isEmpty()) return null
            return GifFrames(width, height, frames, delays.toIntArray())
        }

        /** The picture row that stored row [stored] holds. */
        private fun rowOf(stored: Int, height: Int, interlaced: Boolean): Int {
            if (!interlaced) return stored
            val pass1 = (height + 7) / 8
            val pass2 = (height + 3) / 8
            val pass3 = (height + 1) / 4
            return when {
                stored < pass1 -> stored * 8
                stored < pass1 + pass2 -> (stored - pass1) * 8 + 4
                stored < pass1 + pass2 + pass3 -> (stored - pass1 - pass2) * 4 + 2
                else -> (stored - pass1 - pass2 - pass3) * 2 + 1
            }
        }
    }

    /** Palette indexes of [count] pixels; a stream that ends early leaves the rest at index 0. */
    private fun lzw(data: ByteArray, minCode: Int, count: Int): ByteArray {
        val out = ByteArray(count)
        val clear = 1 shl minCode
        val end = clear + 1
        val prefix = ShortArray(4096)
        val suffix = ByteArray(4096)
        val stack = ByteArray(4097)
        for (i in 0 until clear) suffix[i] = i.toByte()

        var codeSize = minCode + 1
        var mask = (1 shl codeSize) - 1
        var next = clear + 2
        var old = -1
        var first = 0
        var bits = 0
        var bitCount = 0
        var pos = 0
        var written = 0

        while (written < count) {
            while (bitCount < codeSize) {
                if (pos >= data.size) return out
                bits = bits or ((data[pos++].toInt() and 0xFF) shl bitCount)
                bitCount += 8
            }
            var code = bits and mask
            bits = bits ushr codeSize
            bitCount -= codeSize

            if (code == clear) {
                codeSize = minCode + 1
                mask = (1 shl codeSize) - 1
                next = clear + 2
                old = -1
                continue
            }
            if (code == end) break
            if (old == -1) {
                if (code >= clear) return out
                out[written++] = suffix[code]
                old = code
                first = code
                continue
            }
            if (code > next) return out
            val incoming = code
            var top = 0
            if (code == next) {
                stack[top++] = first.toByte()
                code = old
            }
            while (code >= clear) {
                stack[top++] = suffix[code]
                code = prefix[code].toInt()
            }
            first = suffix[code].toInt() and 0xFF
            stack[top++] = first.toByte()
            if (next < 4096) {
                prefix[next] = old.toShort()
                suffix[next] = first.toByte()
                next++
                if (next and mask == 0 && next < 4096) {
                    codeSize++
                    mask = (1 shl codeSize) - 1
                }
            }
            old = incoming
            while (top > 0 && written < count) out[written++] = stack[--top]
        }
        return out
    }
}
