package com.savedex.app.launch

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import com.savedex.core.data.access.StorageAccess
import com.savedex.core.data.access.StorageAccessManager
import com.savedex.core.domain.Game
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Finds the ROM of a game: the one remembered for it, else the file next to the save with the same base name,
 * through plain files or through the SAF tree the save came from, else the one a search of the whole device found.
 */
@Singleton
class RomLocator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val storageAccess: StorageAccessManager,
) {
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

    /** The ROM chosen for a game that has just become part of another one. */
    fun move(fromGameId: String, toGameId: String) {
        val rom = prefs.getString(key(fromGameId), null) ?: return
        prefs.edit().remove(key(fromGameId)).apply { if (!prefs.contains(key(toGameId))) putString(key(toGameId), rom) }.apply()
    }

    /** Searches every place SaveDex may read and remembers where each game is. Slow: call it off the main thread. */
    @Synchronized
    fun searchDevice() {
        val roots = when (val access = storageAccess.currentAccess()) {
            is StorageAccess.Full -> (listOf(access.root) + access.otherVolumes).map { FileNode(it) }
            is StorageAccess.Scoped -> pickedTrees().mapNotNull { DocumentNode.root(context, it) }
            StorageAccess.Unavailable -> return
        }
        val best = RomSearch.best(RomSearch.search(roots))
        prefs.edit().apply {
            prefs.all.keys.filter { it.startsWith(FOUND) }.forEach { remove(it) }
            best.forEach { (code, rom) -> putString(FOUND + code, rom.ref.serialize()) }
        }.apply()
    }

    private fun found(gameCode: String): RomRef? =
        prefs.getString(FOUND + gameCode, null)?.let(RomRef::parse)?.takeIf { exists(it) }

    /** Every folder the user has linked, not only the last one. */
    private fun pickedTrees(): List<Uri> = context.contentResolver.persistedUriPermissions
        .filter { it.isReadPermission && DocumentsContract.isTreeUri(it.uri) }.map { it.uri }

    /**
     * The URI by which the emulator [packageName] can read the ROM at a plain [path]. First the one of its own games
     * folder, then one through a folder linked in SaveDex, and last SaveDex's own provider; SaveDex lends its access
     * to these two.
     */
    fun uriFor(path: String, packageName: String?): String? =
        packageName?.let { readableBy(it, path) } ?: throughLinkedFolder(path) ?: throughProvider(path)

    private fun readableBy(packageName: String, path: String): String? {
        val uid = runCatching { context.packageManager.getPackageUid(packageName, 0) }.getOrNull() ?: return null
        return LaunchPlanner.treeUrisForPath(path).firstOrNull {
            context.checkUriPermission(Uri.parse(it), -1, uid, Intent.FLAG_GRANT_READ_URI_PERMISSION) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun throughProvider(path: String): String? = runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.roms", File(path)).toString()
    }.getOrNull()

    private fun throughLinkedFolder(path: String): String? {
        val direct = LaunchPlanner.documentUriForPath(path) ?: return null
        val documentId = DocumentsContract.getDocumentId(Uri.parse(direct))
        val tree = pickedTrees().firstOrNull { tree ->
            tree.authority == EXTERNAL_STORAGE && documentId.startsWith(DocumentsContract.getTreeDocumentId(tree).trimEnd('/') + "/")
        } ?: return null
        return DocumentsContract.buildDocumentUriUsingTree(tree, documentId).toString()
    }

    /** [gameCode] is the code of the save ("SW", "Pt"); without it only the remembered and neighbouring ROMs count. */
    fun find(game: Game, gameCode: String?): RomRef? {
        nearby(game)?.let { return it }
        if (gameCode == null) return null
        found(gameCode)?.let { return it }
        searchDevice()
        return found(gameCode)
    }

    private fun nearby(game: Game): RomRef? {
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
        const val FOUND = "found_"
        const val EXTERNAL_STORAGE = "com.android.externalstorage.documents"
    }
}
