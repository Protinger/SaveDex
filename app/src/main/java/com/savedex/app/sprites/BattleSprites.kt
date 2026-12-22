package com.savedex.app.sprites

/**
 * Where the battle front sprite of a creature in a Gen 1-5 game comes from: the per-game folders of the public
 * PokeAPI sprites collection, pinned to one commit. Only URL rules live here, nothing is bundled; the files are
 * fetched at runtime and cached like every other picture.
 */
internal object BattleSprites {
    private const val BASE =
        "https://raw.githubusercontent.com/PokeAPI/sprites/d7b009d97244ac1454f6ef44ed808ad5b9f8edab/sprites/pokemon/versions/"

    /** PKHeX version code (lowercase) to its folder. */
    private val folders = mapOf(
        "rd" to "generation-i/red-blue",
        "bu" to "generation-i/red-blue",
        "gn" to "generation-i/red-blue",
        "yw" to "generation-i/yellow",
        "gd" to "generation-ii/gold",
        "si" to "generation-ii/silver",
        "c" to "generation-ii/crystal",
        "r" to "generation-iii/ruby-sapphire",
        "s" to "generation-iii/ruby-sapphire",
        "e" to "generation-iii/emerald",
        "fr" to "generation-iii/firered-leafgreen",
        "lg" to "generation-iii/firered-leafgreen",
        "d" to "generation-iv/diamond-pearl",
        "p" to "generation-iv/diamond-pearl",
        "pt" to "generation-iv/platinum",
        "hg" to "generation-iv/heartgold-soulsilver",
        "ss" to "generation-iv/heartgold-soulsilver",
        "b" to "generation-v/black-white",
        "w" to "generation-v/black-white",
        "b2" to "generation-v/black-white",
        "w2" to "generation-v/black-white",
    )

    private val lastSpecies = mapOf(1 to 151, 2 to 251, 3 to 386, 4 to 493, 5 to 649)

    fun isGif(url: String): Boolean = url.endsWith(".gif")

    /** The big HOME-style egg is smooth art: it is shrunk with filtering instead of by whole pixels. */
    fun isSmooth(url: String): Boolean = url == BoxIcons.HOME_EGG_URL

    private const val RAW = "https://raw.githubusercontent.com/"
    private const val CRYSTAL_EGG = RAW + "pret/pokecrystal/" + BoxIcons.CRYSTAL_PIN + "/gfx/pokemon/egg/front.png"
    private const val RUBY_EGG = RAW + "pret/pokeruby/" + BoxIcons.RUBY_PIN + "/graphics/pokemon/egg/pic.png"
    private const val EMERALD_EGG = RAW + "pret/pokeemerald/" + BoxIcons.EMERALD_PIN + "/graphics/pokemon/egg/front.png"
    private const val FIRERED_EGG = RAW + "pret/pokefirered/" + BoxIcons.FIRERED_PIN + "/graphics/pokemon/egg/front.png"
    private const val PLATINUM_EGG = RAW + "pret/pokeplatinum/" + BoxIcons.PLATINUM_PIN + "/res/pokemon/egg/front.png"
    private const val MANAPHY = 490

    /** Sheets that hold several frames: only the first picture is wanted. Null for single pictures. */
    fun cropFor(url: String): Crop? = when (url) {
        CRYSTAL_EGG -> Crop(0, 0, 40, 40)
        PLATINUM_EGG -> Crop(0, 0, 80, 80)
        else -> null
    }

    /**
     * The egg a game showed on its battle screens, in order of preference. Gen 2 to 4 come from the pret disassemblies
     * (pinned, palette inside the PNG), HGSS and Gen 5 from PokeAPI (with the Manaphy egg), and everything else (Gen 1
     * has no eggs, Gen 6+, the bank) is the HOME-style egg. Never empty.
     */
    fun eggCandidates(gameCode: String?, species: Int): List<String> {
        val manaphy = species == MANAPHY
        fun api(folder: String): List<String> {
            val root = "$BASE$folder/"
            return listOfNotNull(if (manaphy) root + "egg-manaphy.png" else null, root + "egg.png")
        }
        return when (GameGroup.of(gameCode)) {
            GameGroup.C -> listOf(CRYSTAL_EGG)
            GameGroup.RS -> listOf(RUBY_EGG)
            GameGroup.E -> listOf(EMERALD_EGG)
            GameGroup.FRLG -> listOf(FIRERED_EGG)
            GameGroup.DP, GameGroup.PT -> listOf(PLATINUM_EGG)
            GameGroup.HGSS -> api("generation-iv/heartgold-soulsilver")
            GameGroup.BW, GameGroup.B2W2 -> api("generation-v/black-white")
            else -> listOf(BoxIcons.HOME_EGG_URL)
        }
    }

    /**
     * URLs to try in order; the first that exists wins. Empty when the game has no battle sprites here (Gen 6+,
     * unknown codes, species the game does not have), in which case the HOME picture is used.
     */
    fun candidates(gameCode: String?, species: Int, form: Int, shiny: Boolean, female: Boolean): List<String> {
        val code = gameCode?.trim()?.lowercase() ?: return emptyList()
        val folder = folders[code] ?: return emptyList()
        val generation = GameGroup.of(code)?.generation ?: return emptyList()
        if (species !in 1..(lastSpecies[generation] ?: return emptyList())) return emptyList()

        val files = listOfNotNull(SpriteForms.formFile(species, form), species.toString()).distinct()
        val root = "$BASE$folder/"
        val paths = ArrayList<String>()
        for (file in files) {
            when (generation) {
                // No shiny and no female in Gen 1; the transparent copies come first.
                1 -> {
                    paths += "transparent/$file.png"
                    paths += "$file.png"
                }
                2 -> if (shiny) {
                    paths += "shiny/$file.png"
                } else {
                    paths += "transparent/$file.png"
                    paths += "$file.png"
                }
                3 -> paths += (if (shiny) "shiny/" else "") + "$file.png"
                else -> {
                    val shinyDir = if (shiny) "shiny/" else ""
                    val tryFemale = female && SpriteForms.hasFemaleFile(file)
                    if (generation == 5) {
                        if (tryFemale) paths += "animated/${shinyDir}female/$file.gif"
                        paths += "animated/$shinyDir$file.gif"
                    }
                    if (tryFemale) paths += "${shinyDir}female/$file.png"
                    paths += "$shinyDir$file.png"
                }
            }
        }
        return paths.distinct().map { root + it }
    }
}

/** Pixel clean-up for static battle sprites. Pure arrays, so it runs in unit tests. */
internal object BattlePixels {
    private const val SMALLEST_SHARE = 0.74f
    private const val LARGEST_SHARE = 0.94f

    /**
     * Scale for a creature of [width]x[height] pixels (without margins) so that all generations show alike in the same
     * box, whatever the resolution of their art. A creature that filled its [canvasSide] takes nearly the whole box;
     * a tiny one stays a little smaller, never lost in the middle.
     */
    fun scaleFor(width: Int, height: Int, canvasSide: Int, boxWidth: Float, boxHeight: Float): Float {
        if (width <= 0 || height <= 0 || boxWidth <= 0f || boxHeight <= 0f) return 0f
        val presence = (maxOf(width, height).toFloat() / canvasSide.coerceAtLeast(1)).coerceIn(0f, 1f)
        val share = SMALLEST_SHARE + (LARGEST_SHARE - SMALLEST_SHARE) * presence
        return minOf(boxWidth / width, boxHeight / height) * share
    }

    /**
     * Some files (the Gen 2 shiny ones) come with a solid backdrop. When the corner is opaque, every pixel of that
     * colour reachable from the edges is made transparent; the same colour inside the creature stays.
     */
    fun clearEdgeBackdrop(pixels: IntArray, width: Int, height: Int) {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return
        val backdrop = pixels[0]
        if (backdrop ushr 24 != 0xFF) return
        val stack = IntArray(width * height)
        var top = 0
        fun push(x: Int, y: Int) {
            if (x !in 0 until width || y !in 0 until height) return
            val i = y * width + x
            if (pixels[i] != backdrop) return
            pixels[i] = 0
            stack[top++] = i
        }
        for (x in 0 until width) {
            push(x, 0)
            push(x, height - 1)
        }
        for (y in 0 until height) {
            push(0, y)
            push(width - 1, y)
        }
        while (top > 0) {
            val i = stack[--top]
            val x = i % width
            val y = i / width
            push(x + 1, y)
            push(x - 1, y)
            push(x, y + 1)
            push(x, y - 1)
        }
    }
}
