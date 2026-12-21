package com.savedex.app.sprites

private const val PRET = "https://raw.githubusercontent.com/pret/"
private const val SHOWDOWN = "https://play.pokemonshowdown.com/sprites/trainers/"

internal enum class SheetDecode {
    /** Palette sheet whose top-left pixel is the background colour. */
    Key,

    /** Greyscale Game Boy sheet recoloured with a game palette; the lightest grey is the background. */
    Gray,

    /** One standing picture, animated with a small bob. */
    Still,

    /** Animated GIF: the frame numbers are GIF frame indexes and the frame size is the GIF canvas. */
    Gif,
}

internal class WalkFrame(val index: Int, val mirror: Boolean)

internal class TrainerSheet(
    val url: String,
    val decode: SheetDecode,
    /** Colours for the three darker greys, lightest first; null unless [decode] is [SheetDecode.Gray]. */
    val palette: IntArray?,
    val frameWidth: Int,
    val frameHeight: Int,
    val frames: List<WalkFrame>,
) {
    /** Distinct per recolour or frame order, since several games share one file. */
    val key: String = url + "#" + decode + "#" + (palette?.joinToString(",") ?: "") + "#" +
        frames.joinToString(",") { it.index.toString() + if (it.mirror) "m" else "" }
}

internal class SheetEntry(val game: String, val gender: Char, val sheet: TrainerSheet)

/**
 * Where each game's player sprite comes from. Rows: game|gender (m, f or a for the only one)|source|decode|
 * frame size|walk-down frames. Frame numbers count left to right, then down; "m" mirrors the frame.
 * Nothing is bundled: the images are fetched at runtime, the pret ones pinned to a commit.
 */
internal object TrainerSheets {
    private val palettes = mapOf(
        "gb1red" to "F7AA8C,BE3C32,321E1E",
        "gb1blue" to "96BEFF,3C64C8,0F193C",
        "gb1green" to "AADC8C,468C46,14321E",
        "gb1yellow" to "FFE682,C88C28,3C2814",
        "gbcred" to "FFC8A0,E6463C,3C1E2D",
        "gbcblue" to "A0C8FF,3C6EDC,1E1E50",
    )

    private val rows = listOf(
        "RD|a|pret:pokered/1982c0c7c5fee5ce28c6e3406cca1f4dc6b2b9c7/gfx/sprites/red.png|gray:gb1red|16x16|0,3,0,3m",
        "BU|a|pret:pokered/1982c0c7c5fee5ce28c6e3406cca1f4dc6b2b9c7/gfx/sprites/red.png|gray:gb1blue|16x16|0,3,0,3m",
        "GN|a|pret:pokered/1982c0c7c5fee5ce28c6e3406cca1f4dc6b2b9c7/gfx/sprites/red.png|gray:gb1green|16x16|0,3,0,3m",
        "YW|a|pret:pokered/1982c0c7c5fee5ce28c6e3406cca1f4dc6b2b9c7/gfx/sprites/red.png|gray:gb1yellow|16x16|0,3,0,3m",
        "GD|a|pret:pokegold/5141f8d2348550609e7a9d181fb4c82007254805/gfx/sprites/chris.png|gray:gbcred|16x16|0,3,0,3m",
        "SI|a|pret:pokegold/5141f8d2348550609e7a9d181fb4c82007254805/gfx/sprites/chris.png|gray:gbcred|16x16|0,3,0,3m",
        "C|m|pret:pokecrystal/96e5274b540c3b7f82be6622c18b6c419ea81f72/gfx/sprites/chris.png|gray:gbcred|16x16|0,3,0,3m",
        "C|f|pret:pokecrystal/96e5274b540c3b7f82be6622c18b6c419ea81f72/gfx/sprites/kris.png|gray:gbcblue|16x16|0,3,0,3m",
        "R|m|pret:pokeruby/5784633ce4ef7ade1a7f2d2d0c288e3d5e6cdd7f/graphics/object_events/pics/people/brendan/normal.png|key|16x32|0,3,0,4",
        "R|f|pret:pokeruby/5784633ce4ef7ade1a7f2d2d0c288e3d5e6cdd7f/graphics/object_events/pics/people/may/normal.png|key|16x32|0,3,0,4",
        "S|m|pret:pokeruby/5784633ce4ef7ade1a7f2d2d0c288e3d5e6cdd7f/graphics/object_events/pics/people/brendan/normal.png|key|16x32|0,3,0,4",
        "S|f|pret:pokeruby/5784633ce4ef7ade1a7f2d2d0c288e3d5e6cdd7f/graphics/object_events/pics/people/may/normal.png|key|16x32|0,3,0,4",
        "E|m|pret:pokeemerald/6794a61d4d2d1efdc5a8002bd0fd05ac2a06f516/graphics/object_events/pics/people/brendan/walking.png|key|16x32|0,3,0,4",
        "E|f|pret:pokeemerald/6794a61d4d2d1efdc5a8002bd0fd05ac2a06f516/graphics/object_events/pics/people/may/walking.png|key|16x32|0,3,0,4",
        "FR|m|pret:pokefirered/ce6406d8c2eaf46d543c8a2606de0c3cb1951982/graphics/object_events/pics/people/red_normal.png|key|16x32|0,3,0,4",
        "FR|f|pret:pokefirered/ce6406d8c2eaf46d543c8a2606de0c3cb1951982/graphics/object_events/pics/people/green_normal.png|key|16x32|0,3,0,4",
        "LG|m|pret:pokefirered/ce6406d8c2eaf46d543c8a2606de0c3cb1951982/graphics/object_events/pics/people/red_normal.png|key|16x32|0,3,0,4",
        "LG|f|pret:pokefirered/ce6406d8c2eaf46d543c8a2606de0c3cb1951982/graphics/object_events/pics/people/green_normal.png|key|16x32|0,3,0,4",
        "D|m|pret:pokeheartgold/da82c9d3c31ead534cc587721d8ab383fc608006/files/fielddata/field_sprites/player/dp_player_m.png|key|32x32|4,5,6,7",
        "D|f|pret:pokeheartgold/da82c9d3c31ead534cc587721d8ab383fc608006/files/fielddata/field_sprites/player/dp_player_f.png|key|32x32|4,5,6,7",
        "P|m|pret:pokeheartgold/da82c9d3c31ead534cc587721d8ab383fc608006/files/fielddata/field_sprites/player/dp_player_m.png|key|32x32|4,5,6,7",
        "P|f|pret:pokeheartgold/da82c9d3c31ead534cc587721d8ab383fc608006/files/fielddata/field_sprites/player/dp_player_f.png|key|32x32|4,5,6,7",
        "Pt|m|pret:pokeheartgold/da82c9d3c31ead534cc587721d8ab383fc608006/files/fielddata/field_sprites/player/pl_player_m.png|key|32x32|4,5,6,7",
        "Pt|f|pret:pokeheartgold/da82c9d3c31ead534cc587721d8ab383fc608006/files/fielddata/field_sprites/player/pl_player_f.png|key|32x32|4,5,6,7",
        "HG|m|pret:pokeheartgold/da82c9d3c31ead534cc587721d8ab383fc608006/files/fielddata/field_sprites/player/player_m.png|key|32x32|4,5,6,7",
        "HG|f|pret:pokeheartgold/da82c9d3c31ead534cc587721d8ab383fc608006/files/fielddata/field_sprites/player/player_f.png|key|32x32|4,5,6,7",
        "SS|m|pret:pokeheartgold/da82c9d3c31ead534cc587721d8ab383fc608006/files/fielddata/field_sprites/player/player_m.png|key|32x32|4,5,6,7",
        "SS|f|pret:pokeheartgold/da82c9d3c31ead534cc587721d8ab383fc608006/files/fielddata/field_sprites/player/player_f.png|key|32x32|4,5,6,7",
        "B|m|wikidex:Lucho_mini.gif|gif|50x50|0,1,2,3",
        "B|f|wikidex:Liza_mini_NB.gif|gif|20x35|0,2,4,6",
        "W|m|wikidex:Lucho_mini.gif|gif|50x50|0,1,2,3",
        "W|f|wikidex:Liza_mini_NB.gif|gif|20x35|0,2,4,6",
        "B2|m|wikidex:Rizzo_mini.gif|gif|22x29|0,1,2,3",
        "B2|f|wikidex:Nanci_mini.gif|gif|32x32|0,1,2,3",
        "W2|m|wikidex:Rizzo_mini.gif|gif|22x29|0,1,2,3",
        "W2|f|wikidex:Nanci_mini.gif|gif|32x32|0,1,2,3",
        "X|m|ps:calem|still|0x0|-",
        "X|f|ps:serena|still|0x0|-",
        "Y|m|ps:calem|still|0x0|-",
        "Y|f|ps:serena|still|0x0|-",
        "OR|m|ps:brendan|still|0x0|-",
        "OR|f|ps:may|still|0x0|-",
        "AS|m|ps:brendan|still|0x0|-",
        "AS|f|ps:may|still|0x0|-",
        "SN|m|ps:elio|still|0x0|-",
        "SN|f|ps:selene|still|0x0|-",
        "MN|m|ps:elio|still|0x0|-",
        "MN|f|ps:selene|still|0x0|-",
        "US|m|ps:elio-usum|still|0x0|-",
        "US|f|ps:selene-usum|still|0x0|-",
        "UM|m|ps:elio-usum|still|0x0|-",
        "UM|f|ps:selene-usum|still|0x0|-",
        "GP|m|ps:chase|still|0x0|-",
        "GP|f|ps:elaine|still|0x0|-",
        "GE|m|ps:chase|still|0x0|-",
        "GE|f|ps:elaine|still|0x0|-",
        "SW|m|ps:victor|still|0x0|-",
        "SW|f|ps:gloria|still|0x0|-",
        "SH|m|ps:victor|still|0x0|-",
        "SH|f|ps:gloria|still|0x0|-",
        "BD|m|ps:lucas|still|0x0|-",
        "BD|f|ps:dawn|still|0x0|-",
        "SP|m|ps:lucas|still|0x0|-",
        "SP|f|ps:dawn|still|0x0|-",
        "PLA|m|ps:rei|still|0x0|-",
        "PLA|f|ps:akari|still|0x0|-",
        "SL|m|ps:florian-s|still|0x0|-",
        "SL|f|ps:juliana-s|still|0x0|-",
        "VL|m|ps:florian-s|still|0x0|-",
        "VL|f|ps:juliana-s|still|0x0|-",
    )

    val entries: List<SheetEntry> by lazy { rows.map(::parse) }

    fun find(gameVersion: String?, female: Boolean): TrainerSheet? {
        val candidates = entries.filter { it.game.equals(gameVersion, ignoreCase = true) }
        if (candidates.isEmpty()) return null
        val wanted = if (female) 'f' else 'm'
        return (candidates.firstOrNull { it.gender == wanted }
            ?: candidates.firstOrNull { it.gender == 'a' }
            ?: candidates.first()).sheet
    }

    internal fun parse(row: String): SheetEntry {
        val part = row.split('|')
        require(part.size == 6) { "Bad row: $row" }
        val url = when {
            part[2].startsWith("pret:") -> PRET + part[2].removePrefix("pret:")
            part[2].startsWith("wikidex:") -> WikiDex.url(part[2].removePrefix("wikidex:"))
            part[2].startsWith("ps:") -> SHOWDOWN + part[2].removePrefix("ps:") + ".png"
            else -> error("Bad source: $row")
        }
        var palette: IntArray? = null
        val decode = when {
            part[3] == "key" -> SheetDecode.Key
            part[3] == "still" -> SheetDecode.Still
            part[3] == "gif" -> SheetDecode.Gif
            part[3].startsWith("gray:") -> {
                palette = palettes.getValue(part[3].removePrefix("gray:")).split(',')
                    .map { (0xFF000000 or it.toLong(16)).toInt() }.toIntArray()
                SheetDecode.Gray
            }
            else -> error("Bad decode: $row")
        }
        val size = part[4].split('x')
        val frames = if (decode == SheetDecode.Still) {
            emptyList()
        } else {
            part[5].split(',').map { WalkFrame(it.removeSuffix("m").toInt(), it.endsWith("m")) }
        }
        return SheetEntry(part[0], part[1].single(), TrainerSheet(url, decode, palette, size[0].toInt(), size[1].toInt(), frames))
    }
}

/** Cuts and recolours a decoded sheet. Pure arrays, so it runs in unit tests. */
internal object TrainerPixels {
    class Cut(val width: Int, val height: Int, val frames: List<IntArray>)

    /** Source pixels the portrait moves each beat (x, y); the step beats rise one pixel and lean. */
    private val bob = listOf(0 to 0, -1 to -1, 0 to 0, 1 to -1)

    fun cut(sheet: TrainerSheet, width: Int, height: Int, source: IntArray): Cut? {
        if (width <= 0 || height <= 0 || source.size < width * height) return null
        val pixels = source.copyOf(width * height)
        if (sheet.decode == SheetDecode.Gif) return null // decoded through cutGif
        recolour(sheet, pixels)
        return if (sheet.decode == SheetDecode.Still) still(width, height, pixels) else walk(sheet, width, height, pixels)
    }

    private fun recolour(sheet: TrainerSheet, pixels: IntArray) {
        when (sheet.decode) {
            SheetDecode.Key -> {
                val background = pixels[0]
                if (background ushr 24 == 0xFF) {
                    for (i in pixels.indices) if (pixels[i] == background) pixels[i] = 0
                }
            }
            SheetDecode.Gray -> {
                val colours = sheet.palette ?: return
                for (i in pixels.indices) {
                    val grey = pixels[i] and 0xFF
                    pixels[i] = when {
                        pixels[i] ushr 24 == 0 || grey >= 213 -> 0
                        grey >= 128 -> colours[0]
                        grey >= 43 -> colours[1]
                        else -> colours[2]
                    }
                }
            }
            SheetDecode.Still, SheetDecode.Gif -> Unit
        }
    }

    /** Walk frames taken from whole GIF canvases, cropped to the visible bounds shared by all of them. */
    fun cutGif(sheet: TrainerSheet, gif: GifFrames): Cut? {
        if (sheet.decode != SheetDecode.Gif || sheet.frames.isEmpty()) return null
        if (gif.width != sheet.frameWidth || gif.height != sheet.frameHeight) return null
        val cells = sheet.frames.map { frame ->
            val cell = gif.frames.getOrNull(frame.index)?.let { withoutGroundShadow(it, gif.width, gif.height) } ?: return null
            if (frame.mirror) mirrored(cell, gif.width) else cell
        }
        return crop(cells, gif.width, gif.height)
    }

    /**
     * Some ripped overworld GIFs carry the game's grey ground shadow under the feet; the walker draws its own, so
     * light neutral greys (r = g = b, 170-235; darker greys such as Nate's shorts are kept) are cleared from the lowest
     * third of the frame.
     */
    internal fun withoutGroundShadow(cell: IntArray, width: Int, height: Int): IntArray {
        val out = cell.copyOf()
        for (i in (height * 2 / 3) * width until minOf(out.size, width * height)) {
            val c = out[i]
            if (c ushr 24 == 0) continue
            val r = c shr 16 and 0xFF
            val g = c shr 8 and 0xFF
            val b = c and 0xFF
            if (r == g && g == b && r in 170..235) out[i] = 0
        }
        return out
    }

    private fun walk(sheet: TrainerSheet, width: Int, height: Int, pixels: IntArray): Cut? {
        val columns = width / sheet.frameWidth
        val rows = height / sheet.frameHeight
        if (columns <= 0 || rows <= 0 || sheet.frames.isEmpty()) return null
        val cells = sheet.frames.map { frame ->
            if (frame.index >= columns * rows) return null
            val left = frame.index % columns * sheet.frameWidth
            val top = frame.index / columns * sheet.frameHeight
            val cell = crop(pixels, width, left, top, sheet.frameWidth, sheet.frameHeight)
            if (frame.mirror) mirrored(cell, sheet.frameWidth) else cell
        }
        return crop(cells, sheet.frameWidth, sheet.frameHeight)
    }

    private fun crop(cells: List<IntArray>, w: Int, h: Int): Cut? {
        val box = bounds(cells, w, h) ?: return null
        return Cut(box[2] - box[0], box[3] - box[1], cells.map { crop(it, w, box[0], box[1], box[2] - box[0], box[3] - box[1]) })
    }

    private fun still(width: Int, height: Int, pixels: IntArray): Cut? {
        val box = bounds(listOf(pixels), width, height) ?: return null
        val picture = crop(pixels, width, box[0], box[1], box[2] - box[0], box[3] - box[1])
        val w = box[2] - box[0]
        val h = box[3] - box[1]
        val outW = w + 2
        val outH = h + 2
        val frames = bob.map { (dx, dy) ->
            val out = IntArray(outW * outH)
            for (y in 0 until h) for (x in 0 until w) out[(y + 1 + dy) * outW + x + 1 + dx] = picture[y * w + x]
            out
        }
        return Cut(outW, outH, frames)
    }

    private fun crop(source: IntArray, sourceWidth: Int, left: Int, top: Int, w: Int, h: Int): IntArray {
        val out = IntArray(w * h)
        for (y in 0 until h) System.arraycopy(source, (top + y) * sourceWidth + left, out, y * w, w)
        return out
    }

    private fun mirrored(cell: IntArray, w: Int): IntArray {
        val out = IntArray(cell.size)
        for (i in cell.indices) out[i / w * w + (w - 1 - i % w)] = cell[i]
        return out
    }

    /** Left, top, right, bottom (exclusive) of the pixels that are visible in any of the cells. */
    private fun bounds(cells: List<IntArray>, w: Int, h: Int): IntArray? {
        var left = w
        var top = h
        var right = -1
        var bottom = -1
        for (cell in cells) for (i in cell.indices) {
            if (cell[i] ushr 24 == 0) continue
            val x = i % w
            val y = i / w
            if (x < left) left = x
            if (x > right) right = x
            if (y < top) top = y
            if (y > bottom) bottom = y
        }
        return if (right < 0) null else intArrayOf(left, top, right + 1, bottom + 1)
    }
}

/** Original stand-in walker (a cap and a backpack), for games without a sheet or when nothing can be downloaded. */
internal object FallbackWalker {
    const val WIDTH = 16
    const val HEIGHT = 19

    private val maleTop = listOf(
        "................",
        ".....kkkkkk.....",
        "...kcccccccck...",
        "..kCCCCCCCCCCk..",
        "...khsssssshk...",
        "...ksessssesk...",
        "...ksssmmsssk...",
        "....kssssssk....",
        "..bkttttttttkb..",
        "..bktSttttStkb..",
        ".kttkSttttSkttk.",
        ".ksskttttttkssk.",
        "..kkppppppppkk..",
    )
    private val femaleTop = listOf(
        "................",
        ".....kkkkkk.....",
        "...kcccccccck...",
        "..kCCCCCCCCCCk..",
        "...khhsssshhk...",
        "..hksesssseskh..",
        "..hksssmmssskh..",
        "...hksssssskh...",
        "..bkttttttttkb..",
        "..bktSttttStkb..",
        ".kttkSttttSkttk.",
        ".ksskttttttkssk.",
        "..kkppppppppkk..",
        ".kppppppppppppk.",
        ".kPPPPPPPPPPPPk.",
    )
    private val legsStand = listOf(
        "....kLLLLLLk....",
        "....kLLkkLLk....",
        "....kLLkkLLk....",
        "....kLLkkLLk....",
        "..kooookkooook..",
        "..kkkkk..kkkkk..",
    )
    private val legsStep = listOf(
        "....kLLLLLLk....",
        "....kLLkkLLk....",
        "...kookkkLLk....",
        "...kkkk.kLLk....",
        "........kooook..",
        "........kkkkkk..",
    )

    private val male = mapOf(
        'k' to 0xFF23212E, 'c' to 0xFF2AA198, 'C' to 0xFF1B6B66, 'h' to 0xFF6B4226, 's' to 0xFFF1C7A0,
        'e' to 0xFF23212E, 'm' to 0xFFC2605A, 't' to 0xFFF2B632, 'S' to 0xFFB9801C, 'b' to 0xFFE2623D,
        'p' to 0xFF3F4D82, 'o' to 0xFFE8E4D8,
    )
    private val female = mapOf(
        'k' to 0xFF23212E, 'c' to 0xFFA77BE0, 'C' to 0xFF6F4DAF, 'h' to 0xFF4A2D2D, 's' to 0xFFF1C7A0,
        'e' to 0xFF23212E, 'm' to 0xFFC2605A, 't' to 0xFFF2688A, 'S' to 0xFFB84568, 'b' to 0xFF2AA198,
        'p' to 0xFF2F6F8F, 'P' to 0xFF24566F, 'o' to 0xFFE8E4D8,
    )

    /** Stand, step left, stand, step right; each [WIDTH] x [HEIGHT] ARGB. */
    fun frames(female: Boolean): List<IntArray> {
        val top = if (female) femaleTop else maleTop
        val colours = if (female) this.female else male
        val legFill = if (female) 's' else 'p'
        val legRows = if (female) 4 else 6
        fun build(legs: List<String>, flip: Boolean): IntArray {
            val rows = (top + legs.takeLast(legRows).map { it.replace('L', legFill) })
                .map { if (flip) it.reversed() else it }
            val out = IntArray(WIDTH * HEIGHT)
            rows.forEachIndexed { y, row ->
                row.forEachIndexed { x, ch -> out[y * WIDTH + x] = colours[ch]?.toInt() ?: 0 }
            }
            return out
        }
        val stand = build(legsStand, flip = false)
        return listOf(stand, build(legsStep, flip = false), stand, build(legsStep, flip = true))
    }
}
