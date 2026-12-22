package com.savedex.core.domain

import java.io.File
import java.net.URLDecoder

object RealPaths {
    /** Comparable form of a live save path: canonical for plain files, unchanged for document URIs. */
    fun canonical(path: String): String =
        if (path.isBlank() || path.startsWith("content://")) {
            path
        } else {
            runCatching { File(path).canonicalPath }.getOrDefault(path)
        }

    /**
     * The same value for every way of naming one file: a document of a folder the user picked and the plain path
     * full storage access gives are the same save. Only for comparing; the result may not be openable.
     */
    fun identity(path: String): String = canonical(plainPath(path) ?: path)

    /** The plain path of an external storage document URI, or null when [path] is not one. */
    fun plainPath(path: String): String? {
        if (!path.startsWith(EXTERNAL_STORAGE) || DOCUMENT !in path) return null
        val encoded = path.substringAfterLast(DOCUMENT).substringBefore('?')
        val id = runCatching { URLDecoder.decode(encoded.replace("+", "%2B"), "UTF-8") }.getOrNull() ?: return null
        val volume = id.substringBefore(':', "")
        val relative = id.substringAfter(':').trim('/')
        if (volume.isEmpty() || relative.isEmpty()) return null
        return if (volume == "primary") "/storage/emulated/0/$relative" else "/storage/$volume/$relative"
    }

    private const val EXTERNAL_STORAGE = "content://com.android.externalstorage.documents/"
    private const val DOCUMENT = "/document/"
}
