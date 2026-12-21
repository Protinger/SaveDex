package com.savedex.core.data.preview

import android.content.Context
import com.savedex.core.data.db.SaveContentsJson
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SaveEditor
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.SaveSlot
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What a slot would show on the stage: its latest version's trainer, party, place... */
data class SlotPreview(
    val slotId: String,
    /** Null when the slot has no version yet ("Nueva partida"). */
    val versionHash: String?,
    val savedAtMillis: Long?,
    /** Null when the version could not be read or recognised. */
    val contents: SaveContents?,
) {
    val isNewGame: Boolean get() = versionHash == null
}

/**
 * Reads a slot's latest backup through the save editor, once per version hash: kept in memory and as a small
 * JSON file under `filesDir/slot_previews`, so the next time is cheap and needs no editor.
 */
@Singleton
class SlotPreviewStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: SaveRepository,
    private val backups: SaveBackupStore,
    private val editor: SaveEditor,
) {
    private val memory = ConcurrentHashMap<String, SaveContents>()
    private val directory: File get() = File(context.filesDir, "slot_previews")

    /** Cache only: never reads a backup or loads the editor. Null when not cached yet. */
    suspend fun cached(slot: SaveSlot): SlotPreview? = withContext(Dispatchers.IO) {
        val version = repository.latestVersion(slot.id)
            ?: return@withContext SlotPreview(slot.id, null, null, null)
        val contents = fromCache(version.hash) ?: return@withContext null
        SlotPreview(slot.id, version.hash, version.timestampEpochMillis, contents)
    }

    /** Cache first, then the editor on the latest backup. */
    suspend fun load(slot: SaveSlot): SlotPreview = withContext(Dispatchers.IO) {
        val version = repository.latestVersion(slot.id)
            ?: return@withContext SlotPreview(slot.id, null, null, null)
        val contents = fromCache(version.hash) ?: runCatching {
            val bytes = backups.read(version.backupPath)
            bytes?.let { editor.inspect(it) }?.copy(boxes = emptyList())
        }.getOrNull()?.also { remember(version.hash, it) }
        SlotPreview(slot.id, version.hash, version.timestampEpochMillis, contents)
    }

    private fun fromCache(hash: String): SaveContents? {
        memory[hash]?.let { return it }
        val file = File(directory, "$hash.json")
        if (!file.isFile) return null
        return runCatching { SaveContentsJson.decode(file.readText()) }.getOrNull()
            ?.also { memory[hash] = it }
    }

    private fun remember(hash: String, contents: SaveContents) {
        memory[hash] = contents
        runCatching {
            directory.mkdirs()
            val target = File(directory, "$hash.json")
            val temp = File(directory, "$hash.json.tmp")
            temp.writeText(SaveContentsJson.encode(contents))
            if (!temp.renameTo(target)) temp.delete()
        }
    }
}
