package com.savedex.core.domain

/**
 * Names from the games themselves. The app stores and compares them in Spanish, as the save reader gives them, and
 * translates them only to show them. [code] is the letter of the category in the term files.
 */
enum class Term(val code: Char) {
    SPECIES('s'), MOVE('m'), ABILITY('a'), NATURE('n'), TYPE('t'), ITEM('i'), FORM('f'), GAME('g'), PLACE('l');

    @Volatile
    private var names: Map<String, String> = emptyMap()

    /** [name] in the language in use, or as it is when there is no translation. */
    fun of(name: String): String = names[name] ?: if (this == PLACE) placeByParts(name) else name

    /** A shop or centre "in" a town, or a zone of a place told apart by its suffix. */
    private fun placeByParts(name: String): String {
        if (names.isEmpty()) return name
        val dot = name.indexOf(BUILDING_MARK)
        if (dot > 0) return tr(name.substring(0, dot)) + BUILDING_MARK + of(name.substring(dot + BUILDING_MARK.length))
        val paren = name.lastIndexOf(" (")
        return if (paren > 0) of(name.substring(0, paren)) + name.substring(paren) else name
    }

    companion object {
        private const val BUILDING_MARK = " · "

        /** The buildings the save reader puts before a town's name. */
        val Buildings = listOf(msg("Centro Pokémon"), msg("Tienda"), msg("Gimnasio"))

        /** Replaces every table with the `letter, Spanish, translation` rows of a term file. */
        fun install(lines: Sequence<String>) {
            val byCode = entries.associate { it.code to HashMap<String, String>() }
            lines.forEach { line ->
                val second = line.indexOf('\t', 2)
                if (second > 0) byCode[line[0]]?.put(line.substring(2, second), line.substring(second + 1))
            }
            entries.forEach { it.names = byCode.getValue(it.code) }
        }
    }
}

private val DefaultBox = Regex("Caja (\\d+)")

/** A box's name; the one the games give it by default is translated, the player's own is left alone. */
fun boxLabel(name: String, index: Int): String {
    if (name.isBlank()) return tr("Caja {0}", index + 1)
    val number = DefaultBox.matchEntire(name)?.groupValues?.get(1) ?: return name
    return tr("Caja {0}", number)
}

/** A slot's name; the ones SaveDex gives by itself are translated, the user's own are left alone. */
fun slotLabel(name: String): String = when (name) {
    msg("Partida principal"), msg("Partida anterior") -> tr(name)
    else -> name
}
