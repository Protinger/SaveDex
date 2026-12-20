package com.savedex.core.data.scan

import androidx.documentfile.provider.DocumentFile

/**
 * [EmulatorFileSystem] backed by a SAF tree, for use when MANAGE_EXTERNAL_STORAGE
 * was denied. Listings are cached because every SAF lookup is a provider query,
 * so an instance is only good for one scan.
 */
class SafFileSystem(root: DocumentFile) : EmulatorFileSystem {

    private val documents = mutableMapOf(SavePath(emptyList()) to root)
    private val listings = mutableMapOf<SavePath, List<SavePath>>()

    override fun isDirectory(path: SavePath): Boolean =
        runCatching { resolve(path)?.isDirectory == true }.getOrDefault(false)

    override fun children(path: SavePath): List<SavePath> {
        listings[path]?.let { return it }
        val directory = resolve(path) ?: return emptyList()
        val children = runCatching {
            directory.listFiles().mapNotNull { document ->
                document.name?.let { name ->
                    path.child(name).also { documents[it] = document }
                }
            }
        }.getOrDefault(emptyList())
        listings[path] = children
        return children
    }

    override fun metadata(path: SavePath): FileMetadata? =
        runCatching {
            resolve(path)?.takeIf { it.exists() }?.let {
                FileMetadata(sizeBytes = it.length(), lastModifiedEpochMillis = it.lastModified())
            }
        }.getOrNull()

    /** The `content://` URI of [path], usable with [com.savedex.core.domain.RealSaveAccess]. */
    fun documentUri(path: SavePath): String? = resolve(path)?.uri?.toString()

    private fun resolve(path: SavePath): DocumentFile? {
        documents[path]?.let { return it }
        if (path.segments.isEmpty()) return null
        children(SavePath(path.segments.dropLast(1)))
        return documents[path]
    }
}
