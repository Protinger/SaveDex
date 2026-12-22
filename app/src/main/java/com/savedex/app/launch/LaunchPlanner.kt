package com.savedex.app.launch

import com.savedex.core.domain.Emulator
import com.savedex.core.domain.tr
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale

/** The console a game runs on, which decides the ROM extensions and which emulators can play it. */
enum class RomSystem(val label: String, val extensions: List<String>, val retroCore: String?) {
    GB("Game Boy", listOf("gb", "gbc", "sgb", "zip", "7z"), "gambatte_libretro_android.so"),
    GBA("Game Boy Advance", listOf("gba", "agb", "zip", "7z"), "mgba_libretro_android.so"),
    NDS("Nintendo DS", listOf("nds", "dsi", "zip", "7z"), "melonds_libretro_android.so"),
    N3DS("Nintendo 3DS", listOf("3ds", "cci", "cia", "cxi", "3dsx", "zip", "7z"), null),
    SWITCH("Nintendo Switch", listOf("nsp", "xci", "nca", "nro", "zip", "7z"), null),
    ;

    companion object {
        fun forGeneration(generation: Int): RomSystem = when (generation) {
            1, 2 -> GB
            3 -> GBA
            4, 5 -> NDS
            6, 7 -> N3DS
            else -> SWITCH
        }
    }
}

/** Where a ROM is: a plain file [path], a [documentUri] (content://), or both. */
data class RomRef(val path: String? = null, val documentUri: String? = null) {
    /** What to remember between sessions. */
    fun serialize(): String = path ?: documentUri.orEmpty()

    companion object {
        fun parse(value: String): RomRef? = when {
            value.isBlank() -> null
            value.startsWith("content://") -> RomRef(documentUri = value)
            else -> RomRef(path = value)
        }
    }
}

/** An intent described without Android types, so it can be tested and then turned into a real Intent. */
data class LaunchSpec(
    val emulator: Emulator,
    val packageName: String,
    val className: String,
    val action: String? = null,
    val categories: List<String> = emptyList(),
    /** Data URI of the intent, always a content:// document URI. */
    val dataUri: String? = null,
    val extras: Map<String, String> = emptyMap(),
    /**
     * Starts the emulator in a fresh task. On by default: an emulator left running in the background still holds
     * the previous game (and save) in memory; replacing its task ends that emulation instead of letting it carry
     * on, or ask, over a save SaveDex has just swapped.
     */
    val clearTask: Boolean = true,
    /**
     * Opens the emulator's own window for an instant before the game. Citra and its forks, started cold straight
     * into a game, restart their screen while it loads and stop responding for some ten seconds.
     */
    val opensMainFirst: Boolean = false,
)

sealed interface LaunchPlan {
    data class Ready(val spec: LaunchSpec) : LaunchPlan

    /** No known emulator is installed: offer the ROM to whatever app can open it. */
    data class Generic(val dataUri: String) : LaunchPlan

    data class Failed(val message: String) : LaunchPlan
}

/** Pure decisions about launching a game: which emulator, which intent, which ROM file. */
object LaunchPlanner {
    private const val RETRO_CLASS = "com.retroarch.browser.retroactivity.RetroActivityFuture"
    private val retroPackages = listOf("com.retroarch.aarch64", "com.retroarch.ra32", "com.retroarch")
    private val myBoyPackages = listOf("com.fastemulator.gba", "com.fastemulator.gbafree")
    private val azaharPackages = listOf("org.azahar_emu.azahar", "io.github.azahar_emu.azahar")

    /** Packages of an emulator, in order of preference. */
    fun packagesOf(emulator: Emulator): List<String> = when (emulator) {
        Emulator.MELONDS -> listOf("me.magnum.melonds")
        Emulator.RETROARCH, Emulator.MGBA -> retroPackages
        Emulator.MYBOY -> myBoyPackages
        Emulator.LIME3DS -> listOf("io.github.lime3ds.android")
        Emulator.AZAHAR -> azaharPackages
        Emulator.EDEN -> listOf("dev.eden.eden_emulator", "dev.legacy.eden_emulator")
        Emulator.SUDACHI -> listOf("org.sudachi.sudachi_emu")
        Emulator.RYUJINX -> emptyList()
    }

    /** Every package SaveDex may launch; the manifest's `queries` must list them all. */
    val allPackages: List<String> =
        Emulator.entries.flatMap { packagesOf(it) }.distinct()

    /** Emulators able to play [system], best first for a game that came from [source]. */
    fun candidates(system: RomSystem, source: Emulator): List<Emulator> {
        val supported = when (system) {
            RomSystem.GB -> listOf(Emulator.RETROARCH)
            RomSystem.GBA -> listOf(Emulator.MYBOY, Emulator.RETROARCH)
            RomSystem.NDS -> listOf(Emulator.MELONDS, Emulator.RETROARCH)
            RomSystem.N3DS -> listOf(Emulator.LIME3DS, Emulator.AZAHAR)
            RomSystem.SWITCH -> listOf(Emulator.EDEN, Emulator.SUDACHI)
        }
        val preferred = if (source == Emulator.MGBA) Emulator.RETROARCH else source
        return if (preferred in supported) listOf(preferred) + (supported - preferred) else supported
    }

    /**
     * Builds the intent for the first candidate that is installed and can take [rom]. [installed] maps an
     * installed emulator to its package name.
     */
    fun plan(system: RomSystem, source: Emulator, rom: RomRef, installed: Map<Emulator, String>): LaunchPlan {
        val candidates = candidates(system, source)
        val available = candidates.filter { it in installed }
        val documentUri = rom.documentUri ?: rom.path?.let(::documentUriForPath)
        val problems = mutableListOf<String>()
        for (emulator in available) {
            val spec = specFor(emulator, installed.getValue(emulator), system, rom, documentUri)
            if (spec != null) return LaunchPlan.Ready(spec)
            problems += emulator.displayName
        }
        if (documentUri != null && available.isEmpty()) return LaunchPlan.Generic(documentUri)
        if (available.isEmpty()) {
            return LaunchPlan.Failed(
                tr("No hay ningún emulador de {0} instalado ({1}).", system.label, candidates.joinToString { it.displayName }),
            )
        }
        return LaunchPlan.Failed(
            tr("{0} necesita la ruta del archivo de la ROM y la que hay es de otro tipo. " +
                "Coloca la ROM junto al guardado o elígela de nuevo.", problems.joinToString()),
        )
    }

    private fun specFor(
        emulator: Emulator,
        packageName: String,
        system: RomSystem,
        rom: RomRef,
        documentUri: String?,
    ): LaunchSpec? = when (emulator) {
        // Source: melonDS-android AndroidManifest (LAUNCH_ROM) and EmulatorActivity (reads intent.data, KEY_URI "uri"); ES-DE.
        Emulator.MELONDS -> documentUri?.let {
            LaunchSpec(
                emulator, packageName, "me.magnum.melonds.ui.emulator.EmulatorActivity",
                action = "me.magnum.melonds.LAUNCH_ROM", dataUri = it, extras = mapOf("uri" to it),
            )
        }
        // Source: ES-DE es_systems.xml, RetroArch entries (ROM, LIBRETRO, CONFIGFILE extras with plain paths).
        Emulator.RETROARCH, Emulator.MGBA -> {
            val core = system.retroCore
            if (rom.path == null || core == null) {
                null
            } else {
                LaunchSpec(
                    Emulator.RETROARCH, packageName, RETRO_CLASS,
                    extras = mapOf(
                        "ROM" to rom.path,
                        "LIBRETRO" to "/data/data/$packageName/cores/$core",
                        "CONFIGFILE" to "/storage/emulated/0/Android/data/$packageName/files/retroarch.cfg",
                    ),
                )
            }
        }
        // Source: ES-DE "My Boy! (Standalone)": ACTION_VIEW with the ROM document URI.
        Emulator.MYBOY -> documentUri?.let {
            LaunchSpec(emulator, packageName, "$packageName.EmulatorActivity", action = ACTION_VIEW, dataUri = it)
        }
        // Source: ES-DE "Lime3DS (Standalone)": clear task/top, data = ROM document URI.
        Emulator.LIME3DS -> documentUri?.let {
            LaunchSpec(
                emulator, packageName, "io.github.lime3ds.android.activities.EmulationActivity",
                dataUri = it, opensMainFirst = true,
            )
        }
        // Source: ES-DE find rules (Azahar activity) and "Azahar (Standalone)".
        Emulator.AZAHAR -> documentUri?.let {
            LaunchSpec(
                emulator, packageName, "org.citra.citra_emu.activities.EmulationActivity",
                dataUri = it, opensMainFirst = true,
            )
        }
        // Source: ES-DE "Eden (Standalone)"; Sudachi is a yuzu fork and is assumed to behave the same.
        Emulator.EDEN -> documentUri?.let {
            LaunchSpec(
                emulator, packageName, "org.yuzu.yuzu_emu.activities.EmulationActivity",
                action = "android.nfc.action.TECH_DISCOVERED", dataUri = it,
            )
        }
        Emulator.SUDACHI -> documentUri?.let {
            LaunchSpec(
                emulator, packageName, "org.sudachi.sudachi_emu.activities.EmulationActivity",
                action = "android.nfc.action.TECH_DISCOVERED", dataUri = it,
            )
        }
        Emulator.RYUJINX -> null
    }

    /** [wanted] if the app has it, else its activity of the same simple name, else [wanted] all the same. */
    fun matchActivity(wanted: String, exported: List<String>): String =
        wanted.takeIf { it in exported }
            ?: exported.firstOrNull { it.substringAfterLast('.') == wanted.substringAfterLast('.') }
            ?: wanted

    const val ACTION_VIEW = "android.intent.action.VIEW"

    // ---- ROM files ----

    private fun normalized(name: String): String =
        Normalizer.normalize(name, Normalizer.Form.NFC).lowercase(Locale.ROOT)

    private fun baseName(fileName: String): String = fileName.substringBeforeLast('.', fileName)

    /**
     * The ROM sitting next to a save: same base name (case and accents composition ignored), an extension of
     * [system]. When several fit, the system's own extension wins over archives.
     */
    fun matchSibling(saveFileName: String, siblings: List<String>, system: RomSystem): String? {
        val wanted = normalized(baseName(saveFileName))
        return siblings
            .mapNotNull { name ->
                val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                val rank = system.extensions.indexOf(ext)
                if (rank >= 0 && normalized(baseName(name)) == wanted) rank to name else null
            }
            .minByOrNull { it.first }
            ?.second
    }

    // ---- Document URIs ----

    private val sharedRoots = listOf("/storage/emulated/0/", "/sdcard/", "/storage/self/primary/")

    /**
     * The externalstorage document URI of a plain file path, the form ES-DE hands to emulators
     * (`content://com.android.externalstorage.documents/document/primary%3ARoms%2FDS%2FGame.nds`).
     */
    fun documentUriForPath(path: String): String? {
        val (volume, relative) = splitVolume(path) ?: return null
        return "content://com.android.externalstorage.documents/document/" + encode("$volume:$relative")
    }

    /**
     * The same file as seen through each folder above it, the nearest first: an emulator that was given one of
     * those folders can read the matching URI, and knows the game by it, but not by the plain document URI.
     */
    fun treeUrisForPath(path: String): List<String> {
        val (volume, relative) = splitVolume(path) ?: return emptyList()
        val document = encode("$volume:$relative")
        return generateSequence(relative.substringBeforeLast('/', "")) { folder ->
            if (folder.isEmpty()) null else folder.substringBeforeLast('/', "")
        }.map { folder ->
            "content://com.android.externalstorage.documents/tree/${encode("$volume:$folder")}/document/$document"
        }.toList()
    }

    private fun splitVolume(path: String): Pair<String, String>? {
        sharedRoots.firstOrNull { path.startsWith(it) }?.let { return "primary" to path.removePrefix(it) }
        val rest = path.removePrefix("/storage/").takeIf { path.startsWith("/storage/") } ?: return null
        val volume = rest.substringBefore('/')
        val relative = rest.substringAfter('/', "")
        if (volume.isEmpty() || relative.isEmpty() || volume == "emulated" || volume == "self") return null
        return volume to relative
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
