package com.savedex.app.launch

import java.text.Normalizer
import java.util.Locale

/** Reads up to [length] bytes of a file at [offset]; null or a short array when it cannot. */
fun interface ByteWindow {
    fun read(offset: Long, length: Int): ByteArray?
}

/**
 * Which Pokémon game a ROM is. The header says it for cartridges and 3DS files, whatever the file is called;
 * Switch files are encrypted, so those go by the title id some of them carry or by their name.
 * Game codes are those of [com.savedex.app.sprites.GameGroup]. No Android types, so it runs in unit tests.
 */
object RomIdentity {
    private val NDS = mapOf(
        "ADA" to "D", "APA" to "P", "CPU" to "Pt", "IPK" to "HG", "IPG" to "SS",
        "IRB" to "B", "IRA" to "W", "IRE" to "B2", "IRD" to "W2",
    )
    private val GBA = mapOf("AXV" to "R", "AXP" to "S", "BPE" to "E", "BPR" to "FR", "BPG" to "LG")
    private val GB = listOf(
        "POKEMON RED" to "RD", "POKEMON BLUE" to "BU", "POKEMON GREEN" to "GN", "POKEMON YEL" to "YW",
        "POKEMON_GLD" to "GD", "POKEMON_SLV" to "SI", "PM_CRYSTAL" to "C",
    )
    private val N3DS = mapOf(
        0x0004000000055D00L to "X", 0x0004000000055E00L to "Y",
        0x000400000011C400L to "OR", 0x000400000011C500L to "AS",
        0x0004000000164800L to "SN", 0x0004000000175E00L to "MN",
        0x00040000001B5000L to "US", 0x00040000001B5100L to "UM",
    )
    private val SWITCH = mapOf(
        "0100abf008968000" to "SW", "01008db008c2c000" to "SH",
        "010003f003a34000" to "GP", "0100187003a36000" to "GE",
        "0100000011d90000" to "BD", "010018e011d92000" to "SP",
        "01001f5010dfa000" to "PLA",
        "0100a3d008c5c000" to "SL", "01008f6008c5e000" to "VL",
    )

    /** Words that name each game in the languages it came out in. Sequels and remakes go first: "Negro 2" is not "Negro". */
    private val NAMES: Map<RomSystem, List<Pair<String, Regex>>> = mapOf(
        RomSystem.GB to names(
            "YW" to "yellow|amarill[oa]|jaune|gelbe?|giall[oa]", "C" to "crystal|cristal|kristall|cristallo",
            "GD" to "gold|oro|or|goldene", "SI" to "silver|plata|argent|silberne|argento",
            "GN" to "green", "BU" to "blue|azul|bleue?|blaue|blu", "RD" to "red|roj[oa]|rouge|rote|ross[oa]",
        ),
        RomSystem.GBA to names(
            "FR" to "fire ?red|rojo fuego|rouge feu|feuerrote|rosso fuoco", "LG" to "leaf ?green|verde hoja|vert feuille|blattgrune|verde foglia",
            "E" to "emerald|esmeralda|emeraude|smaragd|smeraldo", "R" to "ruby|rubi|rubis|rubin|rubino",
            "S" to "sapphire|zafiro|saphir|zaffiro",
        ),
        RomSystem.NDS to names(
            "HG" to "heart ?gold", "SS" to "soul ?silver",
            "B2" to "(black|negr[oa]|noire?|schwarze?|nera)( version| edicion)? ?2", "W2" to "(white|blanc[oa]|blanche|weisse?|bianca)( version| edicion)? ?2",
            "Pt" to "platinum|platino|platine|platin", "D" to "diamond|diamante|diamant", "P" to "pearl|perla|perle",
            "B" to "black|negr[oa]|noire?|schwarze?|nera", "W" to "white|blanc[oa]|blanche|weisse?|bianca",
        ),
        RomSystem.N3DS to names(
            "US" to "ultra ?(sun|sol|soleil|sonne|sole)", "UM" to "ultra ?(moon|luna|lune|mond)",
            "OR" to "omega ?(ruby|rubi|rubis|rubin|rubino)", "AS" to "(alpha|alfa) ?(sapphire|zafiro|saphir|zaffiro)",
            "SN" to "sun|sol|soleil|sonne|sole", "MN" to "moon|luna|lune|mond", "X" to "x", "Y" to "y",
        ),
        RomSystem.SWITCH to names(
            "GP" to "let ?s ?go,? pikachu", "GE" to "let ?s ?go,? (eevee|evoli)",
            "BD" to "brilliant diamond|diamante brillante|diamant etincelant|strahlender diamant", "SP" to "shining pearl|perla reluciente|perle scintillante|leuchtende perle|perla splendente",
            "PLA" to "arceus", "SW" to "sword|espada|epee|schwert|spada", "SH" to "shield|escudo|bouclier|schild|scudo",
            "SL" to "scarlet|escarlata|ecarlate|karmesin|scarlatto", "VL" to "violet|purpura|purpur|violetto",
        ),
    )

    private fun names(vararg rows: Pair<String, String>) = rows.map { (code, words) -> code to Regex("""\b(?:$words)\b""") }

    private val NOT_A_GAME = Regex("""\b(update|upd|dlc|patch|parche|actualizacion|cheats?|textures?|forwarder|save|demo)\b""")
    private const val HEADER_BYTES = 0x200

    fun systemOf(extension: String): RomSystem? = when (extension.lowercase(Locale.ROOT)) {
        "gb", "gbc", "sgb" -> RomSystem.GB
        "gba", "agb" -> RomSystem.GBA
        "nds", "dsi" -> RomSystem.NDS
        "3ds", "cci", "cia", "cxi" -> RomSystem.N3DS
        "nsp", "xci" -> RomSystem.SWITCH
        else -> null
    }

    /** The game in [window], a file (or an entry of an archive) called [name]; null when it is not one of them. */
    fun codeOf(name: String, window: ByteWindow): String? {
        val system = systemOf(name.substringAfterLast('.', "")) ?: return null
        val header = window.read(0, HEADER_BYTES) ?: return null
        return when (system) {
            RomSystem.GB -> text(header, 0x134, 15)?.let { title -> GB.firstOrNull { title.startsWith(it.first) }?.second }
            RomSystem.GBA -> text(header, 0xAC, 3)?.let(GBA::get)
            RomSystem.NDS -> text(header, 0x0C, 3)?.let(NDS::get)
            RomSystem.N3DS -> titleId3ds(header, window)?.let(N3DS::get)
            RomSystem.SWITCH -> switchCode(name, window)
        }
    }

    /** What a file name says, or null. Only names that mention Pokémon count. */
    fun codeFromName(name: String, system: RomSystem): String? {
        val words = plainWords(name.substringBeforeLast('.'))
        if (!words.contains("pok") || NOT_A_GAME.containsMatchIn(words)) return null
        return NAMES.getValue(system).firstOrNull { it.second.containsMatchIn(words) }?.first
    }

    fun looksLikeExtra(name: String): Boolean = NOT_A_GAME.containsMatchIn(plainWords(name.substringBeforeLast('.')))

    /** Lower case, without accents or punctuation. */
    private fun plainWords(name: String): String =
        Normalizer.normalize(name, Normalizer.Form.NFD)
            .replace(Regex("""\p{M}+"""), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .trim()

    private fun text(bytes: ByteArray, offset: Int, length: Int): String? =
        if (bytes.size < offset + length) null else String(bytes, offset, length, Charsets.ISO_8859_1).trimEnd('\u0000', ' ')

    private fun titleId3ds(header: ByteArray, window: ByteWindow): Long? = when (text(header, 0x100, 4)) {
        "NCSD" -> littleEndian(header, 0x108)
        "NCCH" -> littleEndian(header, 0x118)
        else -> titleIdOfCia(header, window)
    }

    /** A CIA: its header gives the size of the certificates, and the ticket after them names the title. */
    private fun titleIdOfCia(header: ByteArray, window: ByteWindow): Long? {
        if (header.size < 0x20 || littleEndian(header, 0).toInt() != 0x2020) return null
        val certificates = littleEndian(header, 8) and 0xFFFFFFFFL
        val ticket = align64(0x2020) + align64(certificates)
        val id = window.read(ticket + 0x1DC, 8)?.takeIf { it.size == 8 } ?: return null
        return id.fold(0L) { value, byte -> (value shl 8) or (byte.toLong() and 0xFF) }
    }

    private fun align64(value: Long): Long = (value + 63) / 64 * 64

    private fun littleEndian(bytes: ByteArray, offset: Int): Long =
        (7 downTo 0).fold(0L) { value, i -> (value shl 8) or (bytes[offset + i].toLong() and 0xFF) }

    /** Title ids show up in the file name, and in the ticket names an NSP lists at its start. */
    private fun switchCode(name: String, window: ByteWindow): String? {
        val lower = name.lowercase(Locale.ROOT)
        SWITCH.entries.firstOrNull { it.key in lower }?.let { return it.value }
        // Updates and add-ons share the start of the id but not its end: such a file does not run on its own.
        if (SWITCH.keys.any { it.take(12) in lower }) return null
        val start = window.read(0, SWITCH_LISTING_BYTES)?.let { String(it, Charsets.ISO_8859_1).lowercase(Locale.ROOT) }.orEmpty()
        SWITCH.entries.firstOrNull { it.key in start }?.let { return it.value }
        return null
    }

    private const val SWITCH_LISTING_BYTES = 8 * 1024
}
