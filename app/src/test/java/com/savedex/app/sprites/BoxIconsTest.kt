package com.savedex.app.sprites

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoxIconsTest {
    private val raw = "https://raw.githubusercontent.com/"
    private val emerald = raw + "pret/pokeemerald/" + BoxIcons.EMERALD_PIN + "/"
    private val ruby = raw + "pret/pokeruby/" + BoxIcons.RUBY_PIN + "/"
    private val firered = raw + "pret/pokefirered/" + BoxIcons.FIRERED_PIN + "/"
    private val platinum = raw + "pret/pokeplatinum/" + BoxIcons.PLATINUM_PIN + "/"
    private val red = raw + "pret/pokered/" + BoxIcons.RED_PIN + "/"
    private val crystal = raw + "pret/pokecrystal/" + BoxIcons.CRYSTAL_PIN + "/"
    private val pokeApi = raw + "PokeAPI/sprites/" + BoxIcons.POKEAPI_PIN + "/sprites/pokemon/versions/"
    private val pokesprite = raw + "msikma/pokesprite/" + BoxIcons.POKESPRITE_PIN + "/"

    private fun urls(code: String?, species: Int, form: Int = 0, female: Boolean = false) =
        BoxIcons.sourceFor(code, species, form, female)?.candidates?.map { it.imageUrl }

    private fun first(code: String, species: Int, form: Int = 0, female: Boolean = false) =
        BoxIcons.sourceFor(code, species, form, female)!!.candidates.first()

    // --- Gen 3 -------------------------------------------------------------------------------------------

    @Test
    fun emeraldBulbasaurAndPikachuUseTheirPaletteIndex() {
        val bulbasaur = first("E", 1)
        assertEquals(emerald + "graphics/pokemon/bulbasaur/icon.png", bulbasaur.imageUrl)
        val palette1 = bulbasaur.recolour as BoxRecolour.Indexed
        assertEquals(emerald + "graphics/pokemon/icon_palettes/icon_palette_1.pal", palette1.url)
        assertEquals(2, bulbasaur.stackedFrames)

        val pikachu = first("E", 25)
        assertEquals(emerald + "graphics/pokemon/pikachu/icon.png", pikachu.imageUrl)
        assertEquals(emerald + "graphics/pokemon/icon_palettes/icon_palette_2.pal", (pikachu.recolour as BoxRecolour.Indexed).url)
    }

    @Test
    fun unownLettersHaveOwnFilesWithBaseFallback() {
        assertEquals(
            listOf(emerald + "graphics/pokemon/unown/d/icon.png", emerald + "graphics/pokemon/unown/a/icon.png"),
            urls("E", 201, form = 3),
        )
        assertEquals(emerald + "graphics/pokemon/unown/exclamation_mark/icon.png", urls("E", 201, form = 26)!!.first())
        assertEquals(emerald + "graphics/pokemon/unown/question_mark/icon.png", urls("E", 201, form = 27)!!.first())
        assertEquals(ruby + "graphics/pokemon/unown/icon_d.png", urls("R", 201, form = 3)!!.first())
        assertEquals(firered + "graphics/pokemon/unown/b/icon.png", urls("FR", 201, form = 1)!!.first())
        // Out of range forms fall back to the A picture, the only base Unown has.
        assertEquals(listOf(emerald + "graphics/pokemon/unown/a/icon.png"), urls("E", 201, form = 40))
    }

    @Test
    fun rubySapphireUseTheirOwnRepositoryAndPalettes() {
        val pikachu = first("S", 25)
        assertEquals(ruby + "graphics/pokemon/pikachu/icon.png", pikachu.imageUrl)
        assertEquals(ruby + "graphics/pokemon_icon_palettes/2.pal", (pikachu.recolour as BoxRecolour.Indexed).url)
    }

    @Test
    fun gen3CoversTheHoennDexAndStopsAtDeoxys() {
        assertEquals(emerald + "graphics/pokemon/deoxys/icon.png", urls("E", 386)!!.first())
        assertNull(urls("E", 387))
        assertEquals(firered + "graphics/pokemon/deoxys/icon.png", urls("LG", 386)!!.first())
    }

    @Test
    fun gen3IconsAnimateOnlyWhenTheyHaveTwoFrames() {
        assertTrue(BoxIcons.sourceFor("E", 1, 0)!!.animated)
        assertFalse(BoxIcons.sourceFor("RD", 1, 0)!!.animated)
        assertFalse(BoxIcons.sourceFor("SW", 1, 0)!!.animated)
    }

    // --- Gen 4 and 5 -------------------------------------------------------------------------------------

    @Test
    fun platinumIconsUseTheSharedPaletteRow() {
        val bulbasaur = first("Pt", 1)
        assertEquals(platinum + "res/pokemon/bulbasaur/icon.png", bulbasaur.imageUrl)
        val recolour = bulbasaur.recolour as BoxRecolour.Indexed
        assertEquals(BoxIcons.PLATINUM_PALETTE_URL, recolour.url)
        assertEquals(1, recolour.row)
        assertEquals(2, (first("Pt", 25).recolour as BoxRecolour.Indexed).row)
    }

    @Test
    fun platinumFormsHaveOwnFoldersAndPalettes() {
        assertEquals(
            listOf(
                platinum + "res/pokemon/rotom/forms/frost/icon.png",
                platinum + "res/pokemon/rotom/icon.png",
            ),
            urls("Pt", 479, form = 3),
        )
        assertEquals(platinum + "res/pokemon/unown/forms/b/icon.png", urls("D", 201, form = 1)!!.first())
        assertEquals(platinum + "res/pokemon/unown/forms/que/icon.png", urls("D", 201, form = 27)!!.first())
        assertEquals(platinum + "res/pokemon/deoxys/forms/speed/icon.png", urls("HG", 386, form = 3)!!.first())
        assertEquals(platinum + "res/pokemon/arceus/icon.png", urls("Pt", 493)!!.first())
        // Burmy: the plant row is 1 and the trash cloak uses row 0.
        assertEquals(1, (first("Pt", 412, form = 0).recolour as BoxRecolour.Indexed).row)
        assertEquals(0, (first("Pt", 412, form = 2).recolour as BoxRecolour.Indexed).row)
        assertNull(urls("Pt", 494))
    }

    @Test
    fun blackWhiteUsePlatinumUpTo493ThenPokeApiGen7() {
        assertEquals(platinum + "res/pokemon/pikachu/icon.png", urls("B", 25)!!.first())
        assertEquals(pokeApi + "generation-vii/icons/494.png", urls("W2", 494)!!.first())
        assertEquals(pokeApi + "generation-vii/icons/649.png", urls("B2", 649)!!.first())
        assertEquals(
            listOf(pokeApi + "generation-vii/icons/649-douse.png", pokeApi + "generation-vii/icons/649.png"),
            urls("B2", 649, form = 1),
        )
        assertNull(urls("B", 650))
        // Gen 5 icons beyond Platinum are single pictures.
        assertFalse(BoxIcons.sourceFor("B", 600, 0)!!.animated)
    }

    // --- Gen 6 to 8 --------------------------------------------------------------------------------------

    @Test
    fun gen6And7UsePokeApiIconFolders() {
        assertEquals(listOf(pokeApi + "generation-vi/icons/1.png"), urls("X", 1))
        assertEquals(pokeApi + "generation-vi/icons/25.png", urls("OR", 25)!!.first())
        assertEquals(pokeApi + "generation-vii/icons/25.png", urls("SN", 25)!!.first())
        assertEquals(pokeApi + "generation-vii/icons/201-b.png", urls("US", 201, form = 1)!!.first())
        assertEquals(pokeApi + "generation-vii/icons/10001.png", urls("UM", 386, form = 1)!!.first())
        assertNull(urls("X", 722))
        assertNull(urls("SM", 808))
    }

    @Test
    fun swordShieldUsesPokespriteGen8WithFormsAndFemales() {
        assertEquals(listOf(pokesprite + "pokemon-gen8/regular/bulbasaur.png"), urls("SW", 1))
        assertEquals(pokesprite + "pokemon-gen8/regular/pikachu.png", urls("SH", 25)!!.first())
        assertEquals(
            listOf(pokesprite + "pokemon-gen8/regular/female/pikachu.png", pokesprite + "pokemon-gen8/regular/pikachu.png"),
            urls("SH", 25, female = true),
        )
        assertEquals(
            listOf(pokesprite + "pokemon-gen8/regular/meowth-galar.png", pokesprite + "pokemon-gen8/regular/meowth.png"),
            urls("SW", 52, form = 2),
        )
        assertEquals(pokesprite + "pokemon-gen8/regular/unown-b.png", urls("SW", 201, form = 1)!!.first())
        assertEquals(pokesprite + "pokemon-gen8/regular/rotom-wash.png", urls("SW", 479, form = 2)!!.first())
        assertEquals(pokesprite + "pokemon-gen8/regular/arceus-fire.png", urls("SW", 493, form = 9)!!.first())
        assertNull(urls("SW", 899))
    }

    @Test
    fun gamesWithoutSourcesKeepHome() {
        for (code in listOf("GP", "GE", "BD", "SP", "PLA", "SL", "VL")) assertNull(code, urls(code, 25))
        assertNull(urls(null, 25))
        assertNull(urls("??", 25))
        assertNull(urls("E", 0))
    }

    // --- Gen 1 and 2 -------------------------------------------------------------------------------------

    @Test
    fun gen1UsesCategorySheetsCutPerGame() {
        // Bulbasaur: grass icon, an 8x16 half mirrored; Pikachu: fairy sheet, 16x16 frames.
        val bulbasaur = first("RD", 1)
        assertEquals(red + "gfx/icons/plant.png", bulbasaur.imageUrl)
        val grass = bulbasaur.recolour as BoxRecolour.GameBoy
        assertTrue(grass.mirrorRight)
        assertEquals(2, grass.crops.size)
        assertEquals(16, grass.crops[0].y)

        val pikachu = first("YW", 25)
        assertEquals(red + "gfx/sprites/fairy.png", pikachu.imageUrl)
        val fairy = pikachu.recolour as BoxRecolour.GameBoy
        assertFalse(fairy.mirrorRight)
        assertEquals(48, fairy.crops[0].y)
        assertEquals(0xFFFFE682.toInt(), fairy.colours[0])
        assertEquals(0xFFF7AA8C.toInt(), (first("RD", 25).recolour as BoxRecolour.GameBoy).colours[0])
        // Shellder and Omanyte lines use the Poké Ball picture, which does not animate.
        assertEquals(red + "gfx/sprites/poke_ball.png", urls("BU", 90)!!.first())
        assertEquals(1, (first("BU", 90).recolour as BoxRecolour.GameBoy).crops.size)
        assertNull(urls("RD", 152))
    }

    @Test
    fun gen2UsesPartyIconsColouredFromTheSpeciesFrontPicture() {
        val bulbasaur = first("C", 1)
        assertEquals(crystal + "gfx/icons/bulbasaur.png", bulbasaur.imageUrl)
        assertEquals(crystal + "gfx/pokemon/bulbasaur/front.png", (bulbasaur.recolour as BoxRecolour.Crystal).url)
        assertEquals(crystal + "gfx/icons/pikachu.png", urls("GD", 25)!!.first())
        assertEquals(crystal + "gfx/pokemon/mr__mime/front.png", (first("SI", 122).recolour as BoxRecolour.Crystal).url)
        val unown = first("C", 201).recolour as BoxRecolour.Crystal
        assertEquals(crystal + "gfx/pokemon/unown/normal.pal", unown.url)
        assertTrue(unown.fromRgbText)
        assertNull(urls("C", 252))
    }

    @Test
    fun keysDifferWhenOnlyThePaletteDiffers() {
        assertTrue(BoxIcons.sourceFor("E", 1, 0)!!.key != BoxIcons.sourceFor("E", 4, 0)!!.key)
        // Ivysaur and Bulbasaur have different files; Gen 1 Red and Blue share a sheet with different colours.
        assertTrue(BoxIcons.sourceFor("RD", 1, 0)!!.key != BoxIcons.sourceFor("BU", 1, 0)!!.key)
    }

    @Test
    fun tablesAreConsistent() {
        assertEquals(151, BoxIconTables.G1_CATEGORIES.length)
        assertEquals(251, BoxIconTables.CRYSTAL.size)
        assertEquals(386, BoxIconTables.GEN3_FOLDERS.size)
        assertEquals(386, BoxIconTables.GEN3_PALETTES.length)
        assertEquals(493, BoxIconTables.PLATINUM_FOLDERS.size)
        assertEquals(493, BoxIconTables.PLATINUM_PALETTES.length)
        assertEquals(898, BoxIconTables.SWSH_SLUGS.size)
        assertEquals("pikachu", BoxIconTables.SWSH_SLUGS[24])
        assertEquals("pikachu", BoxIconTables.GEN3_FOLDERS[24])
        assertEquals("mr-mime", BoxIconTables.SWSH_SLUGS[121])
        assertTrue(BoxIconTables.GEN3_PALETTES.all { it in '0'..'2' })
    }

    // --- Pixel rules -------------------------------------------------------------------------------------

    private fun png(width: Int, height: Int, depth: Int, colourType: Int, rows: List<ByteArray>, plte: ByteArray? = null): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        fun chunk(type: String, body: ByteArray) {
            fun int(v: Int) = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())
            out.write(int(body.size))
            val typed = type.toByteArray(Charsets.ISO_8859_1) + body
            out.write(typed)
            out.write(int(CRC32().also { it.update(typed) }.value.toInt()))
        }
        chunk(
            "IHDR",
            byteArrayOf(0, 0, (width shr 8).toByte(), width.toByte(), 0, 0, (height shr 8).toByte(), height.toByte(), depth.toByte(), colourType.toByte(), 0, 0, 0),
        )
        if (plte != null) chunk("PLTE", plte)
        val data = ByteArrayOutputStream()
        rows.forEach { data.write(0); data.write(it) } // filter type 0 (None)
        val deflater = Deflater()
        deflater.setInput(data.toByteArray())
        deflater.finish()
        val packed = ByteArray(data.size() + 64)
        val n = deflater.deflate(packed)
        deflater.end()
        chunk("IDAT", packed.copyOf(n))
        chunk("IEND", ByteArray(0))
        return out.toByteArray()
    }

    @Test
    fun fourBitIndexedPngKeepsItsRawIndices() {
        // 4x2 image, indices 0 1 2 15 / 3 3 0 7, palette colours that must be ignored.
        val bytes = png(4, 2, 4, 3, listOf(byteArrayOf(0x01, 0x2F), byteArrayOf(0x33, 0x07)), ByteArray(48) { 9 })
        val decoded = BoxIconPixels.decodeIndexed(bytes)!!
        assertTrue(decoded.indexed)
        assertArrayEquals(intArrayOf(0, 1, 2, 15, 3, 3, 0, 7), decoded.samples)
        assertEquals(16, decoded.palette!!.size)
    }

    @Test
    fun indexedRecolourUsesTheChosenPaletteBlockAndKeepsZeroTransparent() {
        val bytes = png(4, 1, 4, 3, listOf(byteArrayOf(0x01, 0x2F)), ByteArray(48))
        val decoded = BoxIconPixels.decodeIndexed(bytes)!!
        val palette = IntArray(32) { 0xFF000000.toInt() or it } // block 1 starts at 16
        val pixels = BoxIconPixels.recolourIndexed(decoded, palette, row = 1, colours = 16)!!
        assertArrayEquals(intArrayOf(0, 0xFF000011.toInt(), 0xFF000012.toInt(), 0xFF00001F.toInt()), pixels)
        assertNull(BoxIconPixels.recolourIndexed(decoded, palette, row = 2, colours = 16))
    }

    @Test
    fun twoBitGreyPngBecomesGameBoyColours() {
        // Levels 0..3 scaled to 0, 85, 170, 255.
        val bytes = png(4, 1, 2, 0, listOf(byteArrayOf(0b00_01_10_11.toByte())))
        val decoded = BoxIconPixels.decodeIndexed(bytes)!!
        assertFalse(decoded.indexed)
        assertArrayEquals(intArrayOf(0, 85, 170, 255), decoded.samples)
        val colours = intArrayOf(0xFF111111.toInt(), 0xFF222222.toInt(), 0xFF333333.toInt())
        assertArrayEquals(
            intArrayOf(0xFF333333.toInt(), 0xFF222222.toInt(), 0xFF111111.toInt(), 0),
            BoxIconPixels.recolourGameBoy(decoded, colours),
        )
        val crystal = BoxIconPixels.recolourCrystal(decoded, intArrayOf(0xFF111111.toInt(), 0xFF222222.toInt()))!!
        assertArrayEquals(intArrayOf(0xFF000000.toInt(), 0xFF222222.toInt(), 0xFF111111.toInt(), 0), crystal)
    }

    @Test
    fun badPngsAreRejected() {
        assertNull(BoxIconPixels.decodeIndexed(ByteArray(10)))
        assertNull(BoxIconPixels.decodeIndexed(png(1, 1, 8, 6, listOf(ByteArray(4)))))
        val truncated = png(4, 2, 4, 3, listOf(byteArrayOf(0x01, 0x2F), byteArrayOf(0x33, 0x07)), ByteArray(48))
        assertNull(BoxIconPixels.decodeIndexed(truncated.copyOf(truncated.size / 2)))
    }

    @Test
    fun paletteTextIsParsed() {
        val jasc = "JASC-PAL\r\n0100\r\n3\r\n98 156 131\r\n0 0 0\r\n255 255 255\r\n"
        assertArrayEquals(
            intArrayOf(0xFF629C83.toInt(), 0xFF000000.toInt(), 0xFFFFFFFF.toInt()),
            BoxIconPixels.parseJasc(jasc),
        )
        assertEquals(0, BoxIconPixels.parseJasc("nope").size)
        val rgb = BoxIconPixels.parseRgbText("\tRGB 15, 15, 16\n\tRGB 31, 00, 07\n")
        assertArrayEquals(intArrayOf(0xFF7B7B84.toInt(), 0xFFFF003A.toInt()), rgb)
        assertNotNull(rgb)
    }

    @Test
    fun cutMirrorsTheLeftHalfAndStackSplitsFrames() {
        // 2x2 picture: a b / c d.
        val pixels = intArrayOf(1, 2, 3, 4)
        val half = BoxIconPixels.cut(pixels, 2, listOf(Crop(0, 0, 1, 2)), mirrorRight = true).single()
        assertEquals(2, half.width)
        assertArrayEquals(intArrayOf(1, 1, 3, 3), half.pixels)
        val frames = BoxIconPixels.stack(pixels, 2, 2, 2)
        assertArrayEquals(intArrayOf(1, 2), frames[0].pixels)
        assertArrayEquals(intArrayOf(3, 4), frames[1].pixels)
        // A crop outside the picture is dropped instead of crashing.
        assertTrue(BoxIconPixels.cut(pixels, 2, listOf(Crop(0, 3, 2, 2)), false).isEmpty())
    }

    @Test
    fun scaleIsWholeWhenEnlargingAndFractionalWhenShrinking() {
        assertEquals(4f, BoxIconPixels.fitScale(32, 32, 140f, 150f), 0f)
        assertEquals(3f, BoxIconPixels.fitScale(40, 30, 130f, 130f), 0f)
        assertEquals(0.5f, BoxIconPixels.fitScale(68, 56, 34f, 40f), 0f)
        assertEquals(0f, BoxIconPixels.fitScale(0, 32, 10f, 10f), 0f)
        assertEquals(1.875f, BoxIconPixels.fitScale(32, 32, 60f, 60f), 0.001f)
    }

    @Test
    fun trimKeepsUnionOfFramesAndAMinimumSide() {
        fun picture(vararg opaque: Pair<Int, Int>): BoxIconPixels.Picture {
            val pixels = IntArray(32 * 32)
            for ((x, y) in opaque) pixels[y * 32 + x] = 0xFF112233.toInt()
            return BoxIconPixels.Picture(32, 32, pixels)
        }
        val wide = BoxIconPixels.trimToContent(listOf(picture(2 to 4, 29 to 30), picture(10 to 6)))
        assertEquals(28, wide[0].width)
        assertEquals(27, wide[0].height)
        assertEquals(0xFF112233.toInt(), wide[0].pixels[0])
        assertEquals(0xFF112233.toInt(), wide[1].pixels[2 * 28 + 8])

        val tiny = BoxIconPixels.trimToContent(listOf(picture(16 to 16)))
        assertEquals(24, tiny[0].width)
        assertEquals(24, tiny[0].height)

        val empty = listOf(BoxIconPixels.Picture(32, 32, IntArray(32 * 32)))
        assertEquals(32, BoxIconPixels.trimToContent(empty)[0].width)
    }
}
