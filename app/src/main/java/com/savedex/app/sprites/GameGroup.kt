package com.savedex.app.sprites

/** Games that share graphics and maps, keyed by the PKHeX version code a save reports (e.g. "B2", "Pt"). */
enum class GameGroup(val generation: Int, vararg val codes: String) {
    G1(1, "RD", "BU", "GN", "YW"),
    C(2, "GD", "SI", "C"),
    RS(3, "R", "S"),
    E(3, "E"),
    FRLG(3, "FR", "LG"),
    DP(4, "D", "P"),
    PT(4, "Pt"),
    HGSS(4, "HG", "SS"),
    BW(5, "B", "W"),
    B2W2(5, "B2", "W2"),
    XY(6, "X", "Y"),
    ORAS(6, "OR", "AS"),
    SM(7, "SN", "MN"),
    USUM(7, "US", "UM"),
    LGPE(7, "GP", "GE"),
    SWSH(8, "SW", "SH"),
    BDSP(8, "BD", "SP"),
    PLA(8, "PLA"),
    SV(9, "SL", "VL"),
    ;

    companion object {
        private val byCode: Map<String, GameGroup> =
            entries.flatMap { group -> group.codes.map { it.lowercase() to group } }.toMap()

        fun of(gameCode: String?): GameGroup? = gameCode?.let { byCode[it.trim().lowercase()] }
    }
}
