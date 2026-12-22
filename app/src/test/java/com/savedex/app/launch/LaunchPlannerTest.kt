package com.savedex.app.launch

import com.savedex.core.domain.Emulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchPlannerTest {
    private val allInstalled = Emulator.entries.mapNotNull { e ->
        LaunchPlanner.packagesOf(e).firstOrNull()?.let { e to it }
    }.toMap()

    private fun ready(plan: LaunchPlan): LaunchSpec = (plan as LaunchPlan.Ready).spec

    @Test
    fun `sibling rom is matched by base name ignoring case and prefers the native extension`() {
        val siblings = listOf("Pokemon Negro 2.zip", "pokémon negro 2.NDS", "Otro.nds", "Pokémon Negro 2.sav")
        assertEquals("pokémon negro 2.NDS", LaunchPlanner.matchSibling("Pokémon Negro 2.sav", siblings, RomSystem.NDS))
        assertEquals("Pokemon Negro 2.zip", LaunchPlanner.matchSibling("Pokemon Negro 2.sav", siblings, RomSystem.NDS))
        assertNull(LaunchPlanner.matchSibling("Pokémon Blanco.sav", siblings, RomSystem.NDS))
        assertNull(LaunchPlanner.matchSibling("Pokemon Negro 2.sav", listOf("Pokemon Negro 2.gba"), RomSystem.NDS))
    }

    @Test
    fun `accents match whatever their unicode composition`() {
        val decomposed = "Pokémon Rojo.gba"
        assertEquals(decomposed, LaunchPlanner.matchSibling("Pokémon Rojo.sav", listOf(decomposed), RomSystem.GBA))
    }

    @Test
    fun `system follows the generation`() {
        assertEquals(RomSystem.GB, RomSystem.forGeneration(2))
        assertEquals(RomSystem.GBA, RomSystem.forGeneration(3))
        assertEquals(RomSystem.NDS, RomSystem.forGeneration(5))
        assertEquals(RomSystem.N3DS, RomSystem.forGeneration(6))
        assertEquals(RomSystem.SWITCH, RomSystem.forGeneration(8))
    }

    @Test
    fun `document uri of a shared storage path`() {
        assertEquals(
            "content://com.android.externalstorage.documents/document/primary%3ARoms%2FDS%2FPok%C3%A9mon%20Negro%202.nds",
            LaunchPlanner.documentUriForPath("/storage/emulated/0/Roms/DS/Pokémon Negro 2.nds"),
        )
        assertEquals(
            "content://com.android.externalstorage.documents/document/1234-ABCD%3ARoms%2Fa.nds",
            LaunchPlanner.documentUriForPath("/storage/1234-ABCD/Roms/a.nds"),
        )
        assertNull(LaunchPlanner.documentUriForPath("/data/local/a.nds"))
        val base = "content://com.android.externalstorage.documents/tree/primary%3A"
        val document = "/document/primary%3ARoms%2FSwitch%2Fa%20b.nsp"
        assertEquals(
            listOf("${base}Roms%2FSwitch$document", "${base}Roms$document", "$base$document"),
            LaunchPlanner.treeUrisForPath("/storage/emulated/0/Roms/Switch/a b.nsp"),
        )
    }

    @Test
    fun `melonDS gets the launch action, the document uri as data and as uri extra`() {
        val spec = ready(
            LaunchPlanner.plan(
                RomSystem.NDS, Emulator.MELONDS, RomRef(path = "/sdcard/Roms/DS/a.nds"), allInstalled,
            ),
        )
        assertEquals("me.magnum.melonds", spec.packageName)
        assertEquals("me.magnum.melonds.LAUNCH_ROM", spec.action)
        assertEquals("me.magnum.melonds.ui.emulator.EmulatorActivity", spec.className)
        assertEquals(spec.dataUri, spec.extras["uri"])
        assertTrue(spec.dataUri!!.startsWith("content://com.android.externalstorage.documents/document/primary%3A"))
    }

    @Test
    fun `retroarch gets rom, libretro and config extras with plain paths`() {
        val spec = ready(
            LaunchPlanner.plan(
                RomSystem.GBA, Emulator.RETROARCH, RomRef(path = "/storage/emulated/0/Roms/Gba/a.gba"), allInstalled,
            ),
        )
        assertEquals("com.retroarch.aarch64", spec.packageName)
        assertEquals("/storage/emulated/0/Roms/Gba/a.gba", spec.extras["ROM"])
        assertEquals("/data/data/com.retroarch.aarch64/cores/mgba_libretro_android.so", spec.extras["LIBRETRO"])
        assertEquals(
            "/storage/emulated/0/Android/data/com.retroarch.aarch64/files/retroarch.cfg",
            spec.extras["CONFIGFILE"],
        )
        assertNull(spec.dataUri)
    }

    @Test
    fun `retroarch picks the core for the system`() {
        val spec = ready(
            LaunchPlanner.plan(RomSystem.NDS, Emulator.RETROARCH, RomRef(path = "/sdcard/a.nds"), mapOf(Emulator.RETROARCH to "com.retroarch")),
        )
        assertTrue(spec.extras.getValue("LIBRETRO").endsWith("/melonds_libretro_android.so"))
    }

    @Test
    fun `my boy and lime3ds take the document uri`() {
        val boy = ready(LaunchPlanner.plan(RomSystem.GBA, Emulator.MYBOY, RomRef(path = "/sdcard/a.gba"), allInstalled))
        assertEquals("android.intent.action.VIEW", boy.action)
        assertEquals("com.fastemulator.gba", boy.packageName)
        val lime = ready(LaunchPlanner.plan(RomSystem.N3DS, Emulator.LIME3DS, RomRef(path = "/sdcard/a.3ds"), allInstalled))
        assertEquals("io.github.lime3ds.android", lime.packageName)
        assertTrue(lime.clearTask)
        assertNull(lime.action)
    }

    @Test
    fun `falls back to another installed emulator when the source is missing`() {
        val onlyRetro = mapOf(Emulator.RETROARCH to "com.retroarch.aarch64")
        val spec = ready(LaunchPlanner.plan(RomSystem.NDS, Emulator.MELONDS, RomRef(path = "/sdcard/a.nds"), onlyRetro))
        assertEquals(Emulator.RETROARCH, spec.emulator)
    }

    @Test
    fun `retroarch is skipped for a rom that only has a content uri`() {
        val uri = "content://x/document/1"
        val plan = LaunchPlanner.plan(
            RomSystem.NDS, Emulator.RETROARCH, RomRef(documentUri = uri),
            mapOf(Emulator.RETROARCH to "com.retroarch", Emulator.MELONDS to "me.magnum.melonds"),
        )
        // melonDS is better for a content uri anyway
        assertEquals(Emulator.MELONDS, ready(plan).emulator)
        val failed = LaunchPlanner.plan(RomSystem.NDS, Emulator.RETROARCH, RomRef(documentUri = uri), mapOf(Emulator.RETROARCH to "com.retroarch"))
        assertTrue(failed is LaunchPlan.Failed)
    }

    @Test
    fun `no emulator installed falls back to a generic viewer or fails without a uri`() {
        val generic = LaunchPlanner.plan(RomSystem.NDS, Emulator.MELONDS, RomRef(path = "/sdcard/a.nds"), emptyMap())
        assertTrue(generic is LaunchPlan.Generic)
        val none = LaunchPlanner.plan(RomSystem.NDS, Emulator.MELONDS, RomRef(path = "/data/a.nds"), emptyMap())
        assertTrue((none as LaunchPlan.Failed).message.contains("instalado"))
    }

    @Test
    fun `rom ref round trips`() {
        assertEquals(RomRef(path = "/sdcard/a.nds"), RomRef.parse(RomRef(path = "/sdcard/a.nds").serialize()))
        assertEquals(RomRef(documentUri = "content://a/b"), RomRef.parse("content://a/b"))
        assertNull(RomRef.parse(""))
    }

    @Test
    fun activityIsFoundWhereverTheInstalledBuildHasIt() {
        val wanted = "io.github.lime3ds.android.activities.EmulationActivity"
        val moved = "org.citra.citra_emu.activities.EmulationActivity"
        assertEquals(moved, LaunchPlanner.matchActivity(wanted, listOf("org.citra.citra_emu.ui.main.MainActivity", moved)))
        assertEquals(wanted, LaunchPlanner.matchActivity(wanted, listOf(moved, wanted)))
        assertEquals(wanted, LaunchPlanner.matchActivity(wanted, emptyList()))
    }
}
