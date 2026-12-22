package com.savedex.core.data.scan

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.savedex.core.data.access.StorageAccess
import com.savedex.core.data.access.StorageAccessManager
import com.savedex.core.domain.Emulator
import com.savedex.core.domain.SaveFile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject

/**
 * Scans for emulator save files using whichever storage access the user has
 * granted, plus a manual fallback ([importManualSave]) for when a save
 * doesn't turn up in the scan — an unrecognized emulator build, a save moved
 * to a custom folder, or a wrong path guess in [com.savedex.core.domain.EmulatorProfiles].
 */
class EmulatorSaveRepository @Inject constructor(
    private val storageAccessManager: StorageAccessManager,
    private val manualSaveFileImporter: ManualSaveFileImporter,
    @ApplicationContext private val context: Context,
) : SaveCandidateSource {

    /** Paths are relative to the access root; see [resolveRealPath]. */
    fun scan(): List<SaveFile> =
        when (val access = storageAccessManager.currentAccess()) {
            is StorageAccess.Full -> scanVolume(access.root)
            is StorageAccess.Scoped -> scopedFileSystem(access.treeUri)
                ?.let { scanTree(it, access.treeUri) }
                .orEmpty()
            StorageAccess.Unavailable -> emptyList()
        }

    override fun candidates(): List<SaveCandidate> =
        when (val access = storageAccessManager.currentAccess()) {
            is StorageAccess.Full -> (listOf(access.root) + access.otherVolumes).flatMap { volume ->
                scanVolume(volume).map { file -> file.toCandidate(plainPath(volume, file.path)) }
            }
            is StorageAccess.Scoped -> {
                val fileSystem = scopedFileSystem(access.treeUri)
                if (fileSystem == null) {
                    emptyList()
                } else {
                    scanTree(fileSystem, access.treeUri).mapNotNull { file ->
                        fileSystem.documentUri(SavePath.parse(file.path))?.let { file.toCandidate(it) }
                    }
                }
            }
            StorageAccess.Unavailable -> emptyList()
        }

    fun createManualSavePickerIntent(): Intent = manualSaveFileImporter.createPickerIntent()

    fun importManualSave(uri: Uri, emulator: Emulator): SaveFile? =
        manualSaveFileImporter.import(uri, emulator)

    /**
     * Resolves a [scan]-produced [SaveFile]'s path to the real path
     * [com.savedex.core.domain.RealSaveAccess] can read and write: a plain
     * filesystem path under [StorageAccess.Full]'s root, or a `content://`
     * document URI walked through [StorageAccess.Scoped]'s tree. Null if that
     * access is gone or the document no longer exists.
     */
    fun resolveRealPath(saveFile: SaveFile): String? =
        when (val access = storageAccessManager.currentAccess()) {
            is StorageAccess.Full -> plainPath(access.root, saveFile.path)
            is StorageAccess.Scoped -> scopedFileSystem(access.treeUri)?.documentUri(SavePath.parse(saveFile.path))
            StorageAccess.Unavailable -> null
        }

    private fun scanVolume(root: File): List<SaveFile> =
        EmulatorScanner(DeviceFileSystem(root), looseDirectories = LooseSaves.COMMON_DIRECTORIES).scan()

    /** The user chose this folder, so all of it is searched. */
    private fun scanTree(fileSystem: SafFileSystem, treeUri: Uri): List<SaveFile> =
        EmulatorScanner(fileSystem, treeRoot = treeRootOf(treeUri), looseDirectories = listOf("")).scan()

    private fun plainPath(root: File, relative: String): String =
        SavePath.parse(relative).segments.fold(root, ::File).path

    private fun scopedFileSystem(treeUri: Uri): SafFileSystem? =
        DocumentFile.fromTreeUri(context, treeUri)?.let(::SafFileSystem)

    /** Which folder of shared storage the user picked, e.g. "primary:Roms/DS" gives Roms/DS. */
    private fun treeRootOf(treeUri: Uri): SavePath {
        if (treeUri.authority != EXTERNAL_STORAGE_AUTHORITY) return SavePath(emptyList())
        val documentId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
        return SavePath.parse(documentId.substringAfter(':', ""))
    }

    private fun SaveFile.toCandidate(realPath: String) =
        SaveCandidate(emulator, fileName, sizeBytes, lastModifiedEpochMillis, realPath)

    private companion object {
        const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
    }
}
