package com.savedex.app.sprites

import java.io.ByteArrayOutputStream
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/**
 * A greyscale or palette-indexed PNG read without Android: [samples] holds palette indices (colour type 3) or grey
 * levels scaled to 0..255 (colour type 0). Palette-indexed icons need their raw indices because the colours come
 * from a separate palette file, and BitmapFactory only hands back the colours the file itself carries.
 */
internal class IndexedPng(
    val width: Int,
    val height: Int,
    val indexed: Boolean,
    val samples: IntArray,
    /** Colours of the PNG's own PLTE chunk (ARGB), or null. */
    val palette: IntArray?,
)

internal object BoxIconPixels {
    private val SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private const val MAX_PIXELS = 1 shl 20

    /** Reads colour type 0 (greyscale) and 3 (palette) PNGs of 1, 2, 4 or 8 bits, not interlaced; null otherwise. */
    fun decodeIndexed(bytes: ByteArray): IndexedPng? {
        if (bytes.size < 33 || !SIGNATURE.indices.all { bytes[it] == SIGNATURE[it] }) return null
        var width = 0
        var height = 0
        var depth = 0
        var colourType = -1
        var palette: IntArray? = null
        val data = ByteArrayOutputStream()
        var pos = 8
        while (pos + 12 <= bytes.size) {
            val length = readInt(bytes, pos)
            val type = String(bytes, pos + 4, 4, Charsets.ISO_8859_1)
            val body = pos + 8
            if (length < 0 || body + length > bytes.size) return null
            when (type) {
                "IHDR" -> {
                    if (length < 13) return null
                    width = readInt(bytes, body)
                    height = readInt(bytes, body + 4)
                    depth = bytes[body + 8].toInt()
                    colourType = bytes[body + 9].toInt()
                    if (bytes[body + 12].toInt() != 0) return null
                }
                "PLTE" -> palette = IntArray(length / 3) { i ->
                    0xFF000000.toInt() or
                        ((bytes[body + i * 3].toInt() and 0xFF) shl 16) or
                        ((bytes[body + i * 3 + 1].toInt() and 0xFF) shl 8) or
                        (bytes[body + i * 3 + 2].toInt() and 0xFF)
                }
                "IDAT" -> data.write(bytes, body, length)
                "IEND" -> pos = bytes.size
            }
            pos = if (type == "IEND") bytes.size else body + length + 4
        }
        if (width <= 0 || height <= 0 || width * height > MAX_PIXELS) return null
        if (colourType != 0 && colourType != 3) return null
        if (depth != 1 && depth != 2 && depth != 4 && depth != 8) return null

        val rowBytes = (width * depth + 7) / 8
        val raw = ByteArray((rowBytes + 1) * height)
        val inflater = Inflater()
        try {
            inflater.setInput(data.toByteArray())
            var filled = 0
            while (filled < raw.size) {
                val n = inflater.inflate(raw, filled, raw.size - filled)
                if (n == 0 && (inflater.finished() || inflater.needsInput() || inflater.needsDictionary())) break
                filled += n
            }
            if (filled < raw.size) return null
        } catch (_: DataFormatException) {
            return null
        } finally {
            inflater.end()
        }

        val unfiltered = unfilter(raw, rowBytes, height, bytesPerPixel = maxOf(1, depth / 8)) ?: return null
        val samples = IntArray(width * height)
        val max = (1 shl depth) - 1
        val indexed = colourType == 3
        for (y in 0 until height) {
            for (x in 0 until width) {
                val bit = x * depth
                val byte = unfiltered[y * rowBytes + bit / 8].toInt() and 0xFF
                val value = (byte shr (8 - depth - bit % 8)) and max
                samples[y * width + x] = if (indexed) value else value * 255 / max
            }
        }
        return IndexedPng(width, height, indexed, samples, palette)
    }

    private fun readInt(bytes: ByteArray, at: Int): Int =
        ((bytes[at].toInt() and 0xFF) shl 24) or ((bytes[at + 1].toInt() and 0xFF) shl 16) or
            ((bytes[at + 2].toInt() and 0xFF) shl 8) or (bytes[at + 3].toInt() and 0xFF)

    private fun unfilter(raw: ByteArray, rowBytes: Int, height: Int, bytesPerPixel: Int): ByteArray? {
        val out = ByteArray(rowBytes * height)
        for (y in 0 until height) {
            val filter = raw[y * (rowBytes + 1)].toInt()
            val src = y * (rowBytes + 1) + 1
            val dst = y * rowBytes
            for (i in 0 until rowBytes) {
                val left = if (i >= bytesPerPixel) out[dst + i - bytesPerPixel].toInt() and 0xFF else 0
                val up = if (y > 0) out[dst - rowBytes + i].toInt() and 0xFF else 0
                val upLeft = if (y > 0 && i >= bytesPerPixel) out[dst - rowBytes + i - bytesPerPixel].toInt() and 0xFF else 0
                val x = raw[src + i].toInt() and 0xFF
                val value = when (filter) {
                    0 -> x
                    1 -> x + left
                    2 -> x + up
                    3 -> x + (left + up) / 2
                    4 -> x + paeth(left, up, upLeft)
                    else -> return null
                }
                out[dst + i] = value.toByte()
            }
        }
        return out
    }

    private fun paeth(a: Int, b: Int, c: Int): Int {
        val p = a + b - c
        val pa = kotlin.math.abs(p - a)
        val pb = kotlin.math.abs(p - b)
        val pc = kotlin.math.abs(p - c)
        return if (pa <= pb && pa <= pc) a else if (pb <= pc) b else c
    }

    /** JASC-PAL text to ARGB colours; empty when the text is not a JASC palette. */
    fun parseJasc(text: String): IntArray {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size < 3 || lines[0] != "JASC-PAL") return IntArray(0)
        val count = lines[2].toIntOrNull() ?: return IntArray(0)
        return lines.drop(3).take(count).map { line ->
            val (r, g, b) = line.split(Regex("\\s+")).map { it.toInt() }
            0xFF000000.toInt() or (r shl 16) or (g shl 8) or b
        }.toIntArray()
    }

    /** pret's "RGB r, g, b" lines (five-bit channels) to ARGB colours. */
    fun parseRgbText(text: String): IntArray =
        Regex("""RGB\s+(\d+),\s*(\d+),\s*(\d+)""").findAll(text).map { m ->
            val (r, g, b) = m.destructured
            0xFF000000.toInt() or (fiveBit(r.toInt()) shl 16) or (fiveBit(g.toInt()) shl 8) or fiveBit(b.toInt())
        }.toList().toIntArray()

    private fun fiveBit(value: Int): Int = (value * 255 + 15) / 31

    /** Index 0 is transparent; the others take their colour from the [palette] block. */
    fun recolourIndexed(source: IndexedPng, palette: IntArray, row: Int, colours: Int): IntArray? {
        if (!source.indexed) return null
        val first = row * colours
        if (first + colours > palette.size) return null
        return IntArray(source.samples.size) { i ->
            val index = source.samples[i]
            if (index == 0 || index >= colours) 0 else palette[first + index]
        }
    }

    /**
     * Greyscale Game Boy art: the lightest grey is the sprite background (transparent), the other three levels take
     * [colours] in order, lightest first. Shares its thresholds with the trainer sprites.
     */
    fun recolourGameBoy(source: IndexedPng, colours: IntArray): IntArray? {
        if (source.indexed || colours.size < 3) return null
        return IntArray(source.samples.size) { i ->
            val grey = source.samples[i]
            when {
                grey >= 213 -> 0
                grey >= 128 -> colours[0]
                grey >= 43 -> colours[1]
                else -> colours[2]
            }
        }
    }

    /** Game Boy Color party icons: white is transparent, then the species' two middle colours, then black. */
    fun recolourCrystal(source: IndexedPng, middle: IntArray): IntArray? {
        if (source.indexed || middle.size < 2) return null
        return IntArray(source.samples.size) { i ->
            val grey = source.samples[i]
            when {
                grey >= 213 -> 0
                grey >= 128 -> middle[0]
                grey >= 43 -> middle[1]
                else -> 0xFF000000.toInt()
            }
        }
    }

    /** The two middle colours of a pret front picture (palette entries 1 and 2), or null. */
    fun middleColours(png: IndexedPng): IntArray? = png.palette?.takeIf { it.size >= 3 }?.let { intArrayOf(it[1], it[2]) }

    class Picture(val width: Int, val height: Int, val pixels: IntArray)

    /** Cuts [crops] out of [pixels] (a [width]-wide image); with [mirrorRight] each crop gets a mirrored copy beside it. */
    fun cut(pixels: IntArray, width: Int, crops: List<Crop>, mirrorRight: Boolean): List<Picture> =
        crops.mapNotNull { crop ->
            if (crop.x < 0 || crop.y < 0 || crop.x + crop.width > width || (crop.y + crop.height) * width > pixels.size) {
                return@mapNotNull null
            }
            val outWidth = if (mirrorRight) crop.width * 2 else crop.width
            val out = IntArray(outWidth * crop.height)
            for (y in 0 until crop.height) {
                for (x in 0 until crop.width) {
                    val value = pixels[(crop.y + y) * width + crop.x + x]
                    out[y * outWidth + x] = value
                    if (mirrorRight) out[y * outWidth + outWidth - 1 - x] = value
                }
            }
            Picture(outWidth, crop.height, out)
        }

    /** Splits a picture of [frames] equal frames stacked top to bottom. */
    fun stack(pixels: IntArray, width: Int, height: Int, frames: Int): List<Picture> {
        if (frames < 1 || height % frames != 0) return listOf(Picture(width, height, pixels))
        val frameHeight = height / frames
        return List(frames) { f ->
            Picture(width, frameHeight, pixels.copyOfRange(f * frameHeight * width, (f + 1) * frameHeight * width))
        }
    }

    /** Whole-pixel scale that fits [width]x[height] in the box; below 1 the picture is shrunk by the nearest fraction. */
    /**
     * Crops every frame to the union of their opaque bounds, so the creature fills its slot instead of floating in the
     * empty margin of the original sheet. The box never shrinks below [minSide] (kept centred), so a tiny creature is
     * not blown up beyond its larger neighbours. Using the union keeps animated frames steady.
     */
    fun trimToContent(pictures: List<Picture>, minSide: Int = 24): List<Picture> {
        val first = pictures.firstOrNull() ?: return pictures
        val w = first.width
        val h = first.height
        if (pictures.any { it.width != w || it.height != h || it.pixels.size < w * h }) return pictures
        var left = w
        var top = h
        var right = -1
        var bottom = -1
        for (picture in pictures) {
            for (y in 0 until h) {
                val row = y * w
                for (x in 0 until w) {
                    if ((picture.pixels[row + x] ushr 24) != 0) {
                        if (x < left) left = x
                        if (x > right) right = x
                        if (y < top) top = y
                        if (y > bottom) bottom = y
                    }
                }
            }
        }
        if (right < 0) return pictures
        var cw = right - left + 1
        var ch = bottom - top + 1
        if (cw < minSide && w >= minSide) {
            left = (left - (minSide - cw) / 2).coerceIn(0, w - minSide)
            cw = minSide
        }
        if (ch < minSide && h >= minSide) {
            top = (top - (minSide - ch) / 2).coerceIn(0, h - minSide)
            ch = minSide
        }
        if (cw == w && ch == h) return pictures
        return pictures.map { picture ->
            val out = IntArray(cw * ch)
            for (y in 0 until ch) System.arraycopy(picture.pixels, (top + y) * w + left, out, y * cw, cw)
            Picture(cw, ch, out)
        }
    }

    fun fitScale(width: Int, height: Int, boxWidth: Float, boxHeight: Float): Float {
        if (width <= 0 || height <= 0 || boxWidth <= 0f || boxHeight <= 0f) return 0f
        val fit = minOf(boxWidth / width, boxHeight / height)
        // Whole-pixel scaling keeps pixel art crisp, but only when it costs little size: in a small slot rounding
        // 1.9x down to 1x would leave one generation's icons at half the size of another's.
        val whole = kotlin.math.floor(fit)
        return if (whole >= 1f && whole / fit >= 0.85f) whole else fit
    }
}
