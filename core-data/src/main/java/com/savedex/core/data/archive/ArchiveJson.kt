package com.savedex.core.data.archive

import com.savedex.core.data.db.PokemonInfoJson
import com.savedex.core.domain.ArchivedGame
import com.savedex.core.domain.ArchivedSlot
import com.savedex.core.domain.BankEntry
import com.savedex.core.domain.BankRepository
import com.savedex.core.domain.Emulator
import com.savedex.core.domain.Game
import com.savedex.core.domain.LibraryArchive
import com.savedex.core.domain.SaveSlot
import com.savedex.core.domain.SaveVersion
import java.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/** The index of an archive: what each file inside it is. Everything read back is checked, as anyone can edit a ZIP. */
internal object ArchiveJson {
    const val FORMAT = 1

    fun encode(archive: LibraryArchive): String = JSONObject()
        .put("app", APP)
        .put("format", FORMAT)
        .put("createdAt", archive.createdAtEpochMillis)
        .put("games", array(archive.games, ::game))
        .put("bank", array(archive.bank, ::bankEntry))
        .toString(1)

    /** Throws [NewerArchiveException] for an archive of a later SaveDex, and anything else for one that is not valid. */
    fun decode(text: String): LibraryArchive {
        val root = JSONObject(text)
        require(root.getString("app") == APP) { "Not a SaveDex archive" }
        if (root.getInt("format") > FORMAT) throw NewerArchiveException()
        return LibraryArchive(
            createdAtEpochMillis = root.getLong("createdAt"),
            games = root.getJSONArray("games").map(::game),
            bank = root.getJSONArray("bank").map(::bankEntry),
        )
    }

    private fun game(archived: ArchivedGame): JSONObject = JSONObject()
        .put("id", archived.game.id)
        .put("title", archived.game.title)
        .put("generation", archived.game.generation)
        .put("emulator", archived.game.sourceEmulator.name)
        .put("path", archived.game.realPath)
        .put("slots", array(archived.slots, ::slot))

    private fun game(json: JSONObject): ArchivedGame {
        val id = json.getString("id").asId()
        return ArchivedGame(
            Game(
                id = id,
                title = json.getString("title"),
                generation = json.getInt("generation"),
                sourceEmulator = Emulator.entries.firstOrNull { it.name == json.getString("emulator") }
                    ?: throw NewerArchiveException(),
                realPath = json.getString("path").asSavePath(),
            ),
            json.getJSONArray("slots").map { slot(it, id) },
        )
    }

    private fun slot(archived: ArchivedSlot): JSONObject = JSONObject()
        .put("id", archived.slot.id)
        .put("name", archived.slot.name)
        .put("active", archived.slot.isActive)
        .put("versions", array(archived.versions, ::version))

    private fun slot(json: JSONObject, gameId: String): ArchivedSlot {
        val id = json.getString("id").asId()
        return ArchivedSlot(
            SaveSlot(id = id, gameId = gameId, name = json.getString("name"), isActive = json.getBoolean("active")),
            json.getJSONArray("versions").map { version(it, id) },
        )
    }

    private fun version(version: SaveVersion): JSONObject = JSONObject()
        .put("id", version.id)
        .put("date", version.timestampEpochMillis)
        .put("sha256", version.hash)
        .put("automatic", version.automatic)
        .put("file", version.backupPath)

    private fun version(json: JSONObject, slotId: String) = SaveVersion(
        id = json.getString("id").asId(),
        slotId = slotId,
        timestampEpochMillis = json.getLong("date"),
        hash = json.getString("sha256"),
        backupPath = json.getString("file"),
        automatic = json.getBoolean("automatic"),
    )

    private fun bankEntry(entry: BankEntry): JSONObject = JSONObject()
        .put("id", entry.id)
        .put("box", entry.box)
        .put("slot", entry.slot)
        .put("format", entry.format)
        .put("originGame", entry.originGame)
        .put("date", entry.depositedAtEpochMillis)
        .put("data", Base64.getEncoder().encodeToString(entry.pkm))
        .put("info", PokemonInfoJson.toJson(entry.info))

    private fun bankEntry(json: JSONObject): BankEntry {
        val box = json.getInt("box")
        val slot = json.getInt("slot")
        require(box in 0 until BankRepository.BOXES && slot in 0 until BankRepository.SLOTS_PER_BOX) { "Bad position" }
        return BankEntry(
            id = json.getString("id").asId(),
            box = box,
            slot = slot,
            pkm = Base64.getDecoder().decode(json.getString("data")),
            format = json.getString("format"),
            info = PokemonInfoJson.fromJson(json.getJSONObject("info")),
            originGame = json.getString("originGame"),
            depositedAtEpochMillis = json.getLong("date"),
        )
    }

    /** Ids become folder names. */
    private fun String.asId(): String = also { require(ID.matches(it)) { "Bad id" } }

    /** SaveDex writes to this path when a version is restored, so it may only lead to shared storage. */
    private fun String.asSavePath(): String = also { path ->
        val shared = path.isEmpty() || SHARED.any { path.startsWith(it) }
        require(shared && path.split('/').none { it == ".." }) { "Bad path" }
    }

    private fun <T> array(items: List<T>, encode: (T) -> JSONObject): JSONArray =
        JSONArray().apply { items.forEach { put(encode(it)) } }

    private fun <T> JSONArray.map(decode: (JSONObject) -> T): List<T> = List(length()) { decode(getJSONObject(it)) }

    private const val APP = "SaveDex"
    private val ID = Regex("[A-Za-z0-9_-]{1,100}")
    private val SHARED = listOf("content://", "/storage/", "/sdcard/", "/mnt/")
}

class NewerArchiveException : Exception("Archive written by a newer version")
