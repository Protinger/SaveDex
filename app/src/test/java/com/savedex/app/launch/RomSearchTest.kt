package com.savedex.app.launch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RomSearchTest {
    private class Node(
        override val name: String,
        private val bytes: ByteArray? = null,
        override val sizeBytes: Long = bytes?.size?.toLong() ?: 0,
        private val zipped: Pair<String, ByteArray>? = null,
        private val inside: List<Node> = emptyList(),
        override val location: String = "",
    ) : RomNode {
        override val isFolder get() = bytes == null && zipped == null
        override val ref get() = RomRef(path = "/$location")
        override fun children() = inside.map { Node(it.name, it.bytes, it.sizeBytes, it.zipped, it.inside, "$location/${it.name}".trim('/')) }
        override fun <T> withBytes(block: (ByteWindow) -> T) = bytes?.let { all ->
            block { offset, length ->
                val from = offset.toInt().coerceAtMost(all.size)
                all.copyOfRange(from, (from + length).coerceAtMost(all.size))
            }
        }
        override fun firstRomInZip() = zipped
    }

    private fun rom(offset: Int, mark: String, size: Int = 0x400) = ByteArray(size).also { mark.toByteArray(Charsets.ISO_8859_1).copyInto(it, offset) }
    private fun nds(code: String) = rom(0x0C, code)
    private fun code(name: String, bytes: ByteArray) = Node(name, bytes).withBytes { RomIdentity.codeOf(name, it) }

    @Test
    fun headersNameTheGameWhateverTheFileIsCalled() {
        assertEquals("W2", code("a.nds", nds("IRDS")))
        assertEquals("B2", code("a.nds", nds("IRES")))
        assertEquals("HG", code("a.nds", nds("IPKS")))
        assertEquals("E", code("a.gba", rom(0xAC, "BPES")))
        assertEquals("RD", code("a.GB", rom(0x134, "POKEMON RED")))
        assertEquals("C", code("a.gbc", rom(0x134, "PM_CRYSTAL\u0000BYTS")))
        assertNull(code("a.nds", nds("ASME")))
        assertNull(code("a.nds", ByteArray(4)))
    }

    @Test
    fun threeDsTitleIds() {
        val card = rom(0x100, "NCSD").also { byteArrayOf(0, 0x50, 0x1B, 0, 0, 0, 4, 0).copyInto(it, 0x108) }
        assertEquals("US", code("a.3ds", card))
        val cia = ByteArray(0x4000)
        byteArrayOf(0x20, 0x20).copyInto(cia, 0)
        byteArrayOf(0, 0x0A).copyInto(cia, 8)
        byteArrayOf(0, 4, 0, 0, 0, 0x1B, 0x51, 0).copyInto(cia, 0x2040 + 0xA00 + 0x1DC)
        assertEquals("UM", code("a.cia", cia))
    }

    @Test
    fun switchFilesGoByTitleIdOrName() {
        assertEquals("SW", code("juego [0100ABF008968000][v0].nsp", ByteArray(16)))
        assertNull(code("juego [0100ABF008968800][v65536].nsp", ByteArray(16)))
        assertEquals("SH", code("x.nsp", rom(0x90, "01008db008c2c0000000000000000003.tik")))
        assertEquals("SW", RomIdentity.codeFromName("Pokemon Sword (1.3.2).nsp", RomSystem.SWITCH))
        assertEquals("SW", RomIdentity.codeFromName("[SWITCH] - [www.x.com] - Pokemon Espada.xci", RomSystem.SWITCH))
        assertEquals("PLA", RomIdentity.codeFromName("Leyendas Pokémon Arceus.xci", RomSystem.SWITCH))
        assertEquals("BD", RomIdentity.codeFromName("Pokémon Diamante Brillante.nsp", RomSystem.SWITCH))
        assertNull(RomIdentity.codeFromName("Metroid Dread.xci", RomSystem.SWITCH))
        assertNull(RomIdentity.codeFromName("Pokemon Sword Update 1.3.2.nsp", RomSystem.SWITCH))
    }

    @Test
    fun namesTellSequelsApart() {
        assertEquals("B2", RomIdentity.codeFromName("Pokémon Negro 2.nds", RomSystem.NDS))
        assertEquals("B", RomIdentity.codeFromName("Pokemon - Edicion Negra.zip", RomSystem.NDS))
        assertEquals("US", RomIdentity.codeFromName("Pokemon Ultra Sun (USA).3ds", RomSystem.N3DS))
        assertEquals("SN", RomIdentity.codeFromName("Pokémon Sol.3ds", RomSystem.N3DS))
    }

    @Test
    fun theWholeDeviceIsSearchedAndTheBestCopyWins() {
        val big = 13_000_000_000L
        val root = Node(
            "",
            inside = listOf(
                Node("Android", inside = listOf(Node("Pokémon Platino.nds", nds("CPUS")))),
                Node(
                    "Download",
                    inside = listOf(
                        Node("[SWITCH] Pokemon Espada.xci", ByteArray(64), big),
                        Node("Pokemon Heart Gold.zip", zipped = "hg.nds" to nds("IPKS")),
                        Node("Pokemon Esmeralda.zip", zipped = "leeme.txt" to ByteArray(3)),
                        Node("Pokemon Ultra Sol.zip", zipped = "us.3ds" to rom(0x100, "NCSD")),
                        Node("Pokemon USUM HD Textures.zip", zipped = "x.nds" to nds("CPUS")),
                    ),
                ),
                Node(
                    "Roms",
                    inside = listOf(
                        Node("Switch", inside = listOf(Node("Pokemon Sword (1.3.2).nsp", ByteArray(64), big), Node("Metroid Dread.xci", ByteArray(64), big))),
                        Node("DS", inside = listOf(Node("Hack genial.nds", nds("IPKE")), Node("Pokémon Oro Heart Gold .nds", nds("IPKS")), Node("Pokémon Negro 2.sav", ByteArray(9)))),
                    ),
                ),
            ),
        )
        val best = RomSearch.best(RomSearch.search(listOf(root))).mapValues { it.value.location }
        assertEquals(
            mapOf("SW" to "Roms/Switch/Pokemon Sword (1.3.2).nsp", "HG" to "Roms/DS/Pokémon Oro Heart Gold .nds"),
            best,
        )
    }
}
