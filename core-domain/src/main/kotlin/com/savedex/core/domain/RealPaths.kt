package com.savedex.core.domain

import java.io.File

object RealPaths {
    /** Comparable form of a live save path: canonical for plain files, unchanged for document URIs. */
    fun canonical(path: String): String =
        if (path.isBlank() || path.startsWith("content://")) {
            path
        } else {
            runCatching { File(path).canonicalPath }.getOrDefault(path)
        }
}
