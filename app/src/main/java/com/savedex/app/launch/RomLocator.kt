package com.savedex.app.launch

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.savedex.core.domain.Game
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Finds the ROM of a game: the one remembered for it, else the file next to the save with the same base name,
 * through plain files or through the SAF tree the save came from.
 */
@Singleton
class RomLocator @Inject constructor(@ApplicationContext private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun remembered(gameId: String): RomRef? =
        prefs.getString(key(gameId), null)?.let(RomRef::parse)?.takeIf { exists(it) }

    fun forget(gameId: String) {
        prefs.edit().remove(key(gameId)).apply()
    }

    /** Keeps a ROM the user picked, with read access that survives restarts. */
    fun remember(gameId: String, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        prefs.edit().putString(key(gameId), uri.toString()).apply()
    }

    fun find(game: Game): RomRef? {
        remembered(game.id)?.let { return it }
        val system = RomSystem.forGeneration(game.generation)
        val found = if (game.realPath.startsWith("content://")) {
            findInTree(Uri.parse(game.realPath), system)
        } else {
            findInDirectory(File(game.realPath), system)
        }
        return found
    }

    private fun findInDirectory(save: File, system: RomSystem): RomRef? {
        val siblings = save.parentFile?.list()?.toList().orEmpty()
        val name = LaunchPlanner.matchSibling(save.name, siblings, system) ?: return null
        return RomRef(path = File(save.parentFile, name).path)
    }

    private fun findInTree(save: Uri, system: RomSystem): RomRef? = runCatching {
        val docId = DocumentsContract.getDocumentId(save)
        val treeId = DocumentsContract.getTreeDocumentId(save)
        val tree = DocumentsContract.buildTreeDocumentUri(save.authority, treeId)
        val parentId = if ('/' in docId) docId.substringBeforeLast('/') else docId.substringBefore(':') + ":"
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        val names = mutableMapOf<String, String>()
        context.contentResolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { cursor ->
            while (cursor.moveToNext()) names[cursor.getString(1)] = cursor.getString(0)
        }
        val saveName = docId.substringAfterLast('/').substringAfterLast(':')
        val match = LaunchPlanner.matchSibling(saveName, names.keys.toList(), system) ?: return@runCatching null
        RomRef(documentUri = DocumentsContract.buildDocumentUriUsingTree(tree, names.getValue(match)).toString())
    }.getOrNull()

    private fun exists(rom: RomRef): Boolean {
        rom.path?.let { return File(it).exists() }
        val uri = rom.documentUri ?: return false
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(Uri.parse(uri), "r")?.use { true } ?: false
        }.getOrDefault(false)
    }

    private fun key(gameId: String) = "rom_$gameId"

    private companion object {
        const val PREFS = "savedex_roms"
    }
}
