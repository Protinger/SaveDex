package com.savedex.app.sprites

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GifDecoderTest {
    private val red = 0xFFFF0000.toInt()
    private val green = 0xFF00FF00.toInt()
    private val blue = 0xFF0000FF.toInt()
    private val white = 0xFFFFFFFF.toInt()

    private val palette = intArrayOf(red, green, blue, white)

    /** Builds GIFs by hand. LZW is a real encoder, so code-size growth and table resets are exercised. */
    private class Builder(private val width: Int, private val height: Int, private val global: IntArray?) {
        private val out = ByteArrayOutputStream()

        init {
            out.write("GIF89a".toByteArray())
            u16(width)
            u16(height)
            val size = global?.let { tableBits(it.size) } ?: 0
            out.write(if (global != null) 0x80 or (size - 1) else 0)
            out.write(0)
            out.write(0)
            global?.let { table(it, size) }
        }

        private fun u16(v: Int) {
            out.write(v and 0xFF)
            out.write(v shr 8 and 0xFF)
        }

        private fun tableBits(colours: Int): Int {
            var bits = 1
            while ((1 shl bits) < colours) bits++
            return bits
        }

        private fun table(colours: IntArray, bits: Int) {
            for (i in 0 until (1 shl bits)) {
                val c = colours.getOrElse(i) { 0 }
                out.write(c shr 16 and 0xFF)
                out.write(c shr 8 and 0xFF)
                out.write(c and 0xFF)
            }
        }

        fun control(disposal: Int, centis: Int, transparent: Int = -1) {
            out.write(0x21)
            out.write(0xF9)
            out.write(4)
            out.write((disposal shl 2) or if (transparent >= 0) 1 else 0)
            u16(centis)
            out.write(maxOf(transparent, 0))
            out.write(0)
        }

        fun image(
            left: Int, top: Int, w: Int, h: Int, indices: IntArray,
            local: IntArray? = null, interlaced: Boolean = false, minCode: Int = 2,
        ) {
            out.write(0x2C)
            u16(left)
            u16(top)
            u16(w)
            u16(h)
            val bits = local?.let { tableBits(it.size) } ?: 0
            out.write((if (local != null) 0x80 or (bits - 1) else 0) or if (interlaced) 0x40 else 0)
            local?.let { table(it, bits) }
            out.write(minCode)
            val packed = lzwEncode(indices, minCode)
            var offset = 0
            while (offset < packed.size) {
                val n = minOf(255, packed.size - offset)
                out.write(n)
                out.write(packed, offset, n)
                offset += n
            }
            out.write(0)
        }

        fun finish(): ByteArray {
            out.write(0x3B)
            return out.toByteArray()
        }
    }

    private companion object {
        fun lzwEncode(pixels: IntArray, minCode: Int): ByteArray {
            val out = ByteArrayOutputStream()
            var acc = 0
            var accBits = 0
            val clear = 1 shl minCode
            val end = clear + 1
            var codeSize = minCode + 1
            fun emit(code: Int) {
                acc = acc or (code shl accBits)
                accBits += codeSize
                while (accBits >= 8) {
                    out.write(acc and 0xFF)
                    acc = acc ushr 8
                    accBits -= 8
                }
            }
            var dict = HashMap<Int, Int>()
            var next = end + 1
            emit(clear)
            var prefix = pixels[0]
            for (i in 1 until pixels.size) {
                val c = pixels[i]
                val key = (prefix shl 8) or c
                val found = dict[key]
                if (found != null) {
                    prefix = found
                } else {
                    emit(prefix)
                    dict[key] = next++
                    if (next - 1 == (1 shl codeSize) && codeSize < 12) codeSize++
                    if (next == 4096) {
                        emit(clear)
                        dict = HashMap()
                        next = end + 1
                        codeSize = minCode + 1
                    }
                    prefix = c
                }
            }
            emit(prefix)
            emit(end)
            if (accBits > 0) out.write(acc and 0xFF)
            return out.toByteArray()
        }
    }

    @Test
    fun decodesASingleFrame() {
        val gif = Builder(3, 2, palette).apply {
            image(0, 0, 3, 2, intArrayOf(0, 1, 2, 3, 2, 1))
        }.finish()
        val decoded = GifDecoder.decode(gif)!!
        assertEquals(3, decoded.width)
        assertEquals(2, decoded.height)
        assertEquals(1, decoded.frames.size)
        assertArrayEquals(intArrayOf(red, green, blue, white, blue, green), decoded.frames[0])
    }

    @Test
    fun transparentIndexLeavesTheCanvasClear() {
        val gif = Builder(2, 2, palette).apply {
            control(disposal = 0, centis = 5, transparent = 1)
            image(0, 0, 2, 2, intArrayOf(0, 1, 1, 2))
        }.finish()
        val decoded = GifDecoder.decode(gif)!!
        assertArrayEquals(intArrayOf(red, 0, 0, blue), decoded.frames[0])
    }

    @Test
    fun twoFramesKeepTheirDelaysAndCompose() {
        val gif = Builder(2, 1, palette).apply {
            control(disposal = 1, centis = 10)
            image(0, 0, 2, 1, intArrayOf(0, 0))
            control(disposal = 1, centis = 25)
            image(1, 0, 1, 1, intArrayOf(2))
        }.finish()
        val decoded = GifDecoder.decode(gif)!!
        assertEquals(2, decoded.frames.size)
        assertArrayEquals(intArrayOf(100, 250), decoded.delaysMs)
        assertArrayEquals(intArrayOf(red, red), decoded.frames[0])
        assertArrayEquals(intArrayOf(red, blue), decoded.frames[1])
        assertEquals(0, decoded.frameAt(99))
        assertEquals(1, decoded.frameAt(100))
        assertEquals(1, decoded.frameAt(349))
        assertEquals(0, decoded.frameAt(350))
    }

    @Test
    fun disposalMethodsClearOrRestore() {
        val gif = Builder(2, 1, palette).apply {
            control(disposal = 1, centis = 10)
            image(0, 0, 2, 1, intArrayOf(0, 0)) // red red, kept
            control(disposal = 3, centis = 10)
            image(0, 0, 1, 1, intArrayOf(1)) // green, then restored
            control(disposal = 2, centis = 10)
            image(1, 0, 1, 1, intArrayOf(2)) // blue, then cleared
            control(disposal = 1, centis = 10)
            image(0, 0, 1, 1, intArrayOf(3)) // white
        }.finish()
        val frames = GifDecoder.decode(gif)!!.frames
        assertArrayEquals(intArrayOf(red, red), frames[0])
        assertArrayEquals(intArrayOf(green, red), frames[1])
        assertArrayEquals(intArrayOf(red, blue), frames[2])
        assertArrayEquals(intArrayOf(white, 0), frames[3])
    }

    @Test
    fun localColourTableOverridesTheGlobalOne() {
        val gif = Builder(2, 1, palette).apply {
            image(0, 0, 2, 1, intArrayOf(0, 1), local = intArrayOf(white, blue))
        }.finish()
        assertArrayEquals(intArrayOf(white, blue), GifDecoder.decode(gif)!!.frames[0])
    }

    @Test
    fun interlacedRowsAreReordered() {
        val height = 10
        // Row r of the picture is colour r % 4. Stored order: 0,8 | 4 | 2,6 | 1,3,5,7,9.
        val stored = listOf(0, 8, 4, 2, 6, 1, 3, 5, 7, 9)
        val indices = stored.flatMap { row -> listOf(row % 4) }.toIntArray()
        val gif = Builder(1, height, palette).apply {
            image(0, 0, 1, height, indices, interlaced = true)
        }.finish()
        val frame = GifDecoder.decode(gif)!!.frames[0]
        for (row in 0 until height) assertEquals("row $row", palette[row % 4], frame[row])
    }

    @Test
    fun largePicturesGrowTheCodeSizeAndResetTheTable() {
        val side = 64
        val random = java.util.Random(7)
        val colours = IntArray(256) { 0xFF000000.toInt() or (it * 0x010203) }
        val indices = IntArray(side * side) { if (it % 7 < 3) random.nextInt(256) else it % 5 }
        val gif = Builder(side, side, colours).apply {
            image(0, 0, side, side, indices, minCode = 8)
        }.finish()
        val frame = GifDecoder.decode(gif)!!.frames[0]
        for (i in indices.indices) assertEquals("pixel $i", colours[indices[i]], frame[i])
    }

    @Test
    fun runsOfOneColourDecode() {
        val indices = IntArray(500) { 2 }
        val gif = Builder(25, 20, palette).apply { image(0, 0, 25, 20, indices) }.finish()
        val frame = GifDecoder.decode(gif)!!.frames[0]
        assertEquals(500, frame.size)
        assertEquals(true, frame.all { it == blue })
    }

    @Test
    fun zeroDelayFallsBackToOneTenthOfASecond() {
        val gif = Builder(1, 1, palette).apply {
            control(disposal = 0, centis = 0)
            image(0, 0, 1, 1, intArrayOf(0))
        }.finish()
        assertArrayEquals(intArrayOf(100), GifDecoder.decode(gif)!!.delaysMs)
    }

    @Test
    fun garbageIsRejected() {
        assertNull(GifDecoder.decode(ByteArray(0)))
        assertNull(GifDecoder.decode("not a gif at all".toByteArray()))
        val good = Builder(3, 2, palette).apply { image(0, 0, 3, 2, intArrayOf(0, 1, 2, 3, 2, 1)) }.finish()
        assertNull(GifDecoder.decode(good.copyOf(20)))
        assertNotNull(GifDecoder.decode(good))
    }
}
