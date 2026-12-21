package com.savedex.app.sprites

/*
 * Which picture a game showed for a creature in its box, and how it is coloured. Pure rules (no Android, no I/O):
 * URL templates pinned to commits, species and form tables, palette choices. The pixels come from
 * BoxIconRepository, downloaded at runtime and never bundled.
 *
 * Sources and faithfulness, per game group:
 *  - G1 (Red/Blue/Yellow): pret/pokered party-menu icons. The game has ten category icons, not one per species;
 *    each is a greyscale sheet recoloured with the game's Game Boy palette.
 *  - C (Gold/Silver/Crystal): pret/pokecrystal party-menu icons (one per type of body shape) coloured with the
 *    species' own two middle colours, which is what the party menu does. Icons never use the shiny palette.
 *  - RS, E, FRLG: pret icon.png of each game (32x64, two frames), recoloured with gMonIconPaletteIndices and the
 *    icon palette files of that game. Gen 3 boxes do not recolour shiny creatures.
 *  - DP, PT, HGSS: the Platinum icon set (pret/pokeplatinum) with its pl_poke_icon palette rows. Diamond/Pearl and
 *    HeartGold/SoulSilver icons live in NARC archives that no public repository exposes as images, so Platinum
 *    is the closest faithful set (APPROXIMATION for DP and HGSS). No shiny recolour.
 *  - BW, B2W2: no faithful source exists. Platinum icons for species 1..493 and PokeAPI generation-vii icons for
 *    494..649 (APPROXIMATION, art style differs between the two halves).
 *  - XY, ORAS: PokeAPI generation-vi icons. SM, USUM: PokeAPI generation-vii icons.
 *  - SWSH: pokesprite gen 8 box sprites (its icons/ folder stops at generation 7).
 *  - LGPE, BDSP, PLA, SV: no source, the caller keeps the HOME picture.
 * A form without its own file falls back to the base form (second candidate), then to HOME.
 */
internal object BoxIcons {
    // Pins: every file is requested at a fixed commit so the art cannot change or move under the app.
    const val POKEAPI_PIN = "d7b009d97244ac1454f6ef44ed808ad5b9f8edab"
    const val RED_PIN = "1982c0c7c5fee5ce28c6e3406cca1f4dc6b2b9c7"
    const val CRYSTAL_PIN = "96e5274b540c3b7f82be6622c18b6c419ea81f72"
    const val RUBY_PIN = "5784633ce4ef7ade1a7f2d2d0c288e3d5e6cdd7f"
    const val EMERALD_PIN = "6794a61d4d2d1efdc5a8002bd0fd05ac2a06f516"
    const val FIRERED_PIN = "ce6406d8c2eaf46d543c8a2606de0c3cb1951982"
    const val PLATINUM_PIN = "27d419a6588771fdef357c8129840139e7d052ab"
    const val POKESPRITE_PIN = "c5aaa610ff2acdf7fd8e2dccd181bca8be9fcb3e"

    private const val RAW = "https://raw.githubusercontent.com/"
    private const val POKEAPI = RAW + "PokeAPI/sprites/" + POKEAPI_PIN + "/sprites/pokemon/versions/"
    private const val RED = RAW + "pret/pokered/" + RED_PIN + "/"
    private const val CRYSTAL = RAW + "pret/pokecrystal/" + CRYSTAL_PIN + "/"
    private const val RUBY = RAW + "pret/pokeruby/" + RUBY_PIN + "/"
    private const val EMERALD = RAW + "pret/pokeemerald/" + EMERALD_PIN + "/"
    private const val FIRERED = RAW + "pret/pokefirered/" + FIRERED_PIN + "/"
    private const val PLATINUM = RAW + "pret/pokeplatinum/" + PLATINUM_PIN + "/"
    private const val POKESPRITE = RAW + "msikma/pokesprite/" + POKESPRITE_PIN + "/"

    const val PLATINUM_PALETTE_URL = PLATINUM + "res/pokemon/.shared/pl_poke_icon.pal"
    private const val GEN3_COLOURS = 16
    private const val PLATINUM_ROW_COLOURS = 16

    /** Game Boy palette per Gen 1 game code: the three darker greys, lightest first (the lightest grey is not used). */
    private val GB_PALETTES: Map<String, IntArray> = mapOf(
        "RD" to "F7AA8C,BE3C32,321E1E",
        "BU" to "96BEFF,3C64C8,0F193C",
        "GN" to "AADC8C,468C46,14321E",
        "YW" to "FFE682,C88C28,3C2814",
    ).mapValues { (_, hex) -> hex.split(',').map { (0xFF000000 or it.toLong(16)).toInt() }.toIntArray() }

    private const val UNOWN_LETTERS = "abcdefghijklmnopqrstuvwxyz"
    private val UNOWN_PLATINUM_FORMS: List<String> =
        UNOWN_LETTERS.drop(1).map { it.toString() } + listOf("exc", "que")

    /** Platinum form folders by PKHeX form index (index 0 is the base form). */
    private val PLATINUM_FORMS: Map<Int, List<String>> = mapOf(
        201 to UNOWN_PLATINUM_FORMS,
        386 to listOf("attack", "defense", "speed"),
        412 to listOf("sandy", "trash"),
        413 to listOf("sandy", "trash"),
        422 to listOf("east_sea"),
        423 to listOf("east_sea"),
        479 to listOf("heat", "wash", "frost", "fan", "mow"),
        487 to listOf("origin"),
        492 to listOf("sky"),
    )

    /** Platinum palette rows that differ from the species' base row, by species and form index. */
    private val PLATINUM_FORM_PALETTES: Map<Pair<Int, Int>, Int> = mapOf(
        (412 to 2) to 0,
        (413 to 2) to 0,
    )

    /** pokesprite form suffixes by PKHeX form index (empty = the base picture). Only forms that exist as files. */
    private val SWSH_FORMS: Map<Int, String> = """
19:,-alola
20:,-alola
26:,-alola
27:,-alola
28:,-alola
37:,-alola
38:,-alola
50:,-alola
51:,-alola
52:,-alola,-galar
53:,-alola
74:,-alola
75:,-alola
76:,-alola
77:,-galar
78:,-galar
79:,-galar
80:,-mega,-galar
83:,-galar
88:,-alola
89:,-alola
103:,-alola
105:,-alola
110:,-galar
122:,-galar
144:,-galar
145:,-galar
146:,-galar
199:,-galar
201:,-b,-c,-d,-e,-f,-g,-h,-i,-j,-k,-l,-m,-n,-o,-p,-q,-r,-s,-t,-u,-v,-w,-x,-y,-z,-exclamation,-question
222:,-galar
263:,-galar
264:,-galar
351:,-sunny,-rainy,-snowy
386:,-attack,-defense,-speed
412:,-sandy,-trash
413:,-sandy,-trash
421:,-sunshine
422:,-east
423:,-east
479:,-heat,-wash,-frost,-fan,-mow
487:,-origin
492:,-sky
493:,-fighting,-flying,-poison,-ground,-rock,-bug,-ghost,-steel,-fire,-water,-grass,-electric,-psychic,-ice,-dragon,-dark,-fairy
555:,-zen,-galar,-galar-zen
554:,-galar
562:,-galar
618:,-galar
649:,-douse,-shock,-burn,-chill
669:,-yellow,-orange,-blue,-white
670:,-yellow,-orange,-blue,-white,-eternal
671:,-yellow,-orange,-blue,-white
676:,-heart,-star,-diamond,-debutante,-matron,-dandy,-la-reine,-kabuki,-pharaoh
716:,-active
745:,-midnight,-dusk
773:,-fighting,-flying,-poison,-ground,-rock,-bug,-ghost,-steel,-fire,-water,-grass,-electric,-psychic,-ice,-dragon,-dark,-fairy
849:,-low-key
875:,-noice
877:,-hangry
888:,-crowned
889:,-crowned
893:,-dada
""".trim().lines().associate { line ->
        // Flattened to "species*100 + form" below; the value is the suffix.
        val (species, suffixes) = line.split(':', limit = 2)
        species.toInt() to suffixes
    }.flatMap { (species, suffixes) ->
        suffixes.split(',').mapIndexed { form, suffix -> (species * 100 + form) to suffix }
    }.toMap()

    /** The HOME-style egg (128x128, smooth art), used where a game has no egg picture of its own. */
    const val HOME_EGG_URL = "https://img.pokemondb.net/sprites/home/normal/egg.png"
    private const val MANAPHY = 490
    private const val EGG_PALETTE = 1

    /**
     * The egg a game showed in its boxes. Gen 2-5 use the game's own egg icon; Gen 6 and 7 the PokeAPI egg icon,
     * Sword/Shield the pokesprite one (both with a Manaphy egg); everything else (the bank, Gen 1 which has no eggs,
     * LGPE/BDSP/PLA/SV) the HOME-style egg, drawn smooth. Never null: there is always an egg to show.
     */
    fun eggSourceFor(gameCode: String?, species: Int): BoxIconSource {
        val manaphy = species == MANAPHY
        fun pokesprite(name: String) = BoxIconCandidate(POKESPRITE + "icons/pokemon/$name.png", BoxRecolour.Photo)
        fun indexed(url: String, palette: String) = BoxIconCandidate(
            url,
            BoxRecolour.Indexed(palette, row = 0, colours = GEN3_COLOURS),
            stackedFrames = 2,
        )
        val candidates: List<BoxIconCandidate> = when (GameGroup.of(gameCode)) {
            GameGroup.C -> listOf(
                BoxIconCandidate(
                    CRYSTAL + "gfx/icons/egg.png",
                    BoxRecolour.Crystal(CRYSTAL + "gfx/pokemon/egg/front.png", fromRgbText = false),
                    stackedFrames = 2,
                ),
            )
            GameGroup.RS -> listOf(
                indexed(RUBY + "graphics/pokemon/egg/icon.png", RUBY + "graphics/pokemon_icon_palettes/$EGG_PALETTE.pal"),
            )
            GameGroup.E -> listOf(
                indexed(EMERALD + "graphics/pokemon/egg/icon.png", EMERALD + "graphics/pokemon/icon_palettes/icon_palette_$EGG_PALETTE.pal"),
            )
            GameGroup.FRLG -> listOf(
                indexed(FIRERED + "graphics/pokemon/egg/icon.png", FIRERED + "graphics/pokemon/icon_palettes/icon_palette_$EGG_PALETTE.pal"),
            )
            GameGroup.DP, GameGroup.PT, GameGroup.HGSS, GameGroup.BW, GameGroup.B2W2 -> listOf(
                BoxIconCandidate(
                    PLATINUM + "res/pokemon/egg/icon.png",
                    BoxRecolour.Indexed(PLATINUM_PALETTE_URL, row = EGG_PALETTE, colours = PLATINUM_ROW_COLOURS),
                    stackedFrames = 2,
                ),
            )
            GameGroup.XY, GameGroup.ORAS, GameGroup.SM, GameGroup.USUM -> listOfNotNull(
                pokesprite("egg-manaphy").takeIf { manaphy },
                BoxIconCandidate(POKEAPI + "generation-vii/icons/egg.png", BoxRecolour.Photo),
            )
            GameGroup.SWSH -> listOfNotNull(pokesprite("egg-manaphy").takeIf { manaphy }, pokesprite("egg"))
            else -> emptyList()
        }
        if (candidates.isEmpty()) {
            val home = BoxIconCandidate(HOME_EGG_URL, BoxRecolour.Photo)
            return BoxIconSource(home.key(), listOf(home), animated = false, smooth = true)
        }
        return BoxIconSource(
            key = candidates.first().key(),
            candidates = candidates,
            animated = candidates.first().recolour !is BoxRecolour.Photo,
        )
    }

    /** What to load for a creature, or null when the game has no box icon source (the caller keeps HOME). */
    fun sourceFor(
        gameCode: String?,
        species: Int,
        form: Int,
        female: Boolean = false,
    ): BoxIconSource? {
        val group = GameGroup.of(gameCode) ?: return null
        if (species < 1) return null
        val code = gameCode!!.trim().uppercase()
        val candidates: List<BoxIconCandidate> = when (group) {
            GameGroup.G1 -> listOfNotNull(gen1(code, species))
            GameGroup.C -> listOfNotNull(crystal(species))
            GameGroup.RS -> gen3(species, form, group)
            GameGroup.E -> gen3(species, form, group)
            GameGroup.FRLG -> gen3(species, form, group)
            GameGroup.DP, GameGroup.PT, GameGroup.HGSS -> platinum(species, form)
            GameGroup.BW, GameGroup.B2W2 ->
                if (species <= 493) platinum(species, form) else pokeApi("generation-vii", species, form, maxSpecies = 649)
            GameGroup.XY, GameGroup.ORAS -> pokeApi("generation-vi", species, form, maxSpecies = 721)
            GameGroup.SM, GameGroup.USUM -> pokeApi("generation-vii", species, form, maxSpecies = 807)
            GameGroup.SWSH -> swsh(species, form, female)
            GameGroup.LGPE, GameGroup.BDSP, GameGroup.PLA, GameGroup.SV -> emptyList()
        }
        if (candidates.isEmpty()) return null
        return BoxIconSource(
            key = candidates.first().key(),
            candidates = candidates,
            animated = group.generation in 3..5 && candidates.first().recolour !is BoxRecolour.Photo,
        )
    }

    // --- Gen 1 ---------------------------------------------------------------------------------------------

    /** Category letters used in [BoxIconTables.G1_CATEGORIES]. */
    private class G1Sheet(val file: String, val sheetHeight: Int, val first: Crop, val second: Crop, val mirrored: Boolean)

    private val G1: Map<Char, G1Sheet> = mapOf(
        // 16x96 sheets of six 16x16 frames: the party menu shows frame 3 and frame 0 in turn (Seel the other way).
        'M' to G1Sheet("gfx/sprites/monster.png", 96, Crop(0, 48, 16, 16), Crop(0, 0, 16, 16), false),
        'D' to G1Sheet("gfx/sprites/bird.png", 96, Crop(0, 48, 16, 16), Crop(0, 0, 16, 16), false),
        'F' to G1Sheet("gfx/sprites/fairy.png", 96, Crop(0, 48, 16, 16), Crop(0, 0, 16, 16), false),
        'W' to G1Sheet("gfx/sprites/seel.png", 96, Crop(0, 0, 16, 16), Crop(0, 48, 16, 16), false),
        // 8x32 sheets of two 8x16 half-pictures; the party menu draws the right half as a mirror of the left.
        'U' to G1Sheet("gfx/icons/bug.png", 32, Crop(0, 16, 8, 16), Crop(0, 0, 8, 16), true),
        'G' to G1Sheet("gfx/icons/plant.png", 32, Crop(0, 16, 8, 16), Crop(0, 0, 8, 16), true),
        'S' to G1Sheet("gfx/icons/snake.png", 32, Crop(0, 0, 8, 16), Crop(0, 16, 8, 16), true),
        'Q' to G1Sheet("gfx/icons/quadruped.png", 32, Crop(0, 0, 8, 16), Crop(0, 16, 8, 16), true),
        // The Poké Ball (also used for the shell and helix lines) only shakes, so it has a single picture.
        'B' to G1Sheet("gfx/sprites/poke_ball.png", 16, Crop(0, 0, 16, 16), Crop(0, 0, 16, 16), false),
    )

    private fun gen1(code: String, species: Int): BoxIconCandidate? {
        val category = BoxIconTables.G1_CATEGORIES.getOrNull(species - 1) ?: return null
        val sheet = G1[category] ?: return null
        val palette = GB_PALETTES[code] ?: GB_PALETTES.getValue("RD")
        val crops = if (category == 'B') listOf(sheet.first) else listOf(sheet.first, sheet.second)
        return BoxIconCandidate(RED + sheet.file, BoxRecolour.GameBoy(palette, crops, sheet.mirrored))
    }

    // --- Gen 2 ---------------------------------------------------------------------------------------------

    private fun crystal(species: Int): BoxIconCandidate? {
        val entry = BoxIconTables.CRYSTAL.getOrNull(species - 1) ?: return null
        val (icon, folder) = entry.split('/')
        // Normal palettes are the middle colours of the species' front picture; Unown ships a palette file instead.
        val palette = if (folder == "unown") {
            BoxRecolour.Crystal(CRYSTAL + "gfx/pokemon/unown/normal.pal", fromRgbText = true)
        } else {
            BoxRecolour.Crystal(CRYSTAL + "gfx/pokemon/$folder/front.png", fromRgbText = false)
        }
        return BoxIconCandidate(CRYSTAL + "gfx/icons/$icon.png", palette, stackedFrames = 2)
    }

    // --- Gen 3 ---------------------------------------------------------------------------------------------

    private fun gen3(species: Int, form: Int, group: GameGroup): List<BoxIconCandidate> {
        if (species !in 1..386) return emptyList()
        val root = when (group) {
            GameGroup.RS -> RUBY
            GameGroup.FRLG -> FIRERED
            else -> EMERALD
        }
        fun palette(index: Int) = BoxRecolour.Indexed(
            url = when (group) {
                GameGroup.RS -> RUBY + "graphics/pokemon_icon_palettes/$index.pal"
                GameGroup.FRLG -> FIRERED + "graphics/pokemon/icon_palettes/icon_palette_$index.pal"
                else -> EMERALD + "graphics/pokemon/icon_palettes/icon_palette_$index.pal"
            },
            row = 0,
            colours = GEN3_COLOURS,
        )
        fun candidate(path: String, paletteIndex: Int) =
            BoxIconCandidate(root + path, palette(paletteIndex), stackedFrames = 2)
        if (species == 201) {
            // Unown letters (0..25 = A..Z, 26 = "!", 27 = "?"); every letter uses palette 0. Unown has no plain icon.png.
            fun letterFile(letter: String) = candidate(
                if (group == GameGroup.RS) "graphics/pokemon/unown/icon_$letter.png" else "graphics/pokemon/unown/$letter/icon.png",
                0,
            )
            val letter = when (form) {
                in 0..25 -> UNOWN_LETTERS[form].toString()
                26 -> "exclamation_mark"
                27 -> "question_mark"
                else -> "a"
            }
            return listOf(letterFile(letter), letterFile("a")).distinctBy { it.imageUrl }
        }
        val folder = BoxIconTables.GEN3_FOLDERS.getOrNull(species - 1) ?: return emptyList()
        val index = BoxIconTables.GEN3_PALETTES[species - 1] - '0'
        return listOf(candidate("graphics/pokemon/$folder/icon.png", index))
    }

    // --- Gen 4 (and the first half of Gen 5) ---------------------------------------------------------------

    private fun platinum(species: Int, form: Int): List<BoxIconCandidate> {
        if (species !in 1..493) return emptyList()
        val folder = BoxIconTables.PLATINUM_FOLDERS[species - 1]
        fun candidate(path: String, row: Int) = BoxIconCandidate(
            imageUrl = PLATINUM + "res/pokemon/$path/icon.png",
            recolour = BoxRecolour.Indexed(PLATINUM_PALETTE_URL, row = row, colours = PLATINUM_ROW_COLOURS),
            stackedFrames = 2,
        )
        val baseRow = BoxIconTables.PLATINUM_PALETTES[species - 1].digitToInt(16)
        val base = candidate(folder, baseRow)
        val formFolder = PLATINUM_FORMS[species]?.getOrNull(form - 1)?.takeIf { form >= 1 }
            ?: return listOf(base)
        val row = PLATINUM_FORM_PALETTES[species to form] ?: baseRow
        return listOf(candidate("$folder/forms/$formFolder", row), base)
    }

    // --- Gen 6 and 7 (PokeAPI icon folders) ----------------------------------------------------------------

    private fun pokeApi(folder: String, species: Int, form: Int, maxSpecies: Int): List<BoxIconCandidate> {
        if (species !in 1..maxSpecies) return emptyList()
        val files = listOfNotNull(SpriteForms.formFile(species, form), species.toString()).distinct()
        return files.map { BoxIconCandidate(POKEAPI + "$folder/icons/$it.png", BoxRecolour.Photo) }
    }

    // --- Sword / Shield ------------------------------------------------------------------------------------

    private fun swsh(species: Int, form: Int, female: Boolean): List<BoxIconCandidate> {
        val slug = BoxIconTables.SWSH_SLUGS.getOrNull(species - 1) ?: return emptyList()
        val suffix = SWSH_FORMS[species * 100 + form].orEmpty()
        fun url(name: String, folder: String = "") = POKESPRITE + "pokemon-gen8/regular/$folder$name.png"
        val names = listOf(slug + suffix, slug).distinct()
        val files = names.flatMap { name ->
            listOfNotNull(url(name, "female/").takeIf { female && name in BoxIconTables.SWSH_FEMALE }, url(name))
        }
        return files.map { BoxIconCandidate(it, BoxRecolour.Photo) }
    }
}

internal class Crop(val x: Int, val y: Int, val width: Int, val height: Int)

/** How the downloaded picture becomes coloured pixels. */
internal sealed interface BoxRecolour {
    /** A normal colour PNG, used as is. */
    data object Photo : BoxRecolour

    /** Palette-indexed PNG whose colours come from [url] (a JASC file); [row] picks the 16-colour block. */
    class Indexed(val url: String, val row: Int, val colours: Int) : BoxRecolour

    /** Greyscale sheet recoloured with three Game Boy colours, cut into [crops] (right half mirrored if asked). */
    class GameBoy(val colours: IntArray, val crops: List<Crop>, val mirrorRight: Boolean) : BoxRecolour

    /** Greyscale icon coloured with the two middle colours read from [url] (a PNG palette or an RGB text file). */
    class Crystal(val url: String, val fromRgbText: Boolean) : BoxRecolour
}

internal class BoxIconCandidate(
    val imageUrl: String,
    val recolour: BoxRecolour,
    /** Animation frames stacked top to bottom in the picture (1 for a single picture or when [recolour] cuts frames). */
    val stackedFrames: Int = 1,
) {
    /** Distinct per picture and recolour, since several creatures share a file with different palettes. */
    fun key(): String = imageUrl + "#" + when (val r = recolour) {
        BoxRecolour.Photo -> "photo"
        is BoxRecolour.Indexed -> "idx:${r.url}:${r.row}"
        is BoxRecolour.GameBoy -> "gb:${r.colours.joinToString(",") { it.toUInt().toString(16) }}"
        is BoxRecolour.Crystal -> "gbc:${r.url}"
    }
}

internal class BoxIconSource(
    val key: String,
    /** Pictures to try in order (form first, then base); the first one that exists is used. */
    val candidates: List<BoxIconCandidate>,
    /** True when the game bobbed this icon between two frames, so the focused cell should too. */
    val animated: Boolean,
    /** True for the big HOME-style picture, which is shrunk smoothly instead of by whole pixels. */
    val smooth: Boolean = false,
)
