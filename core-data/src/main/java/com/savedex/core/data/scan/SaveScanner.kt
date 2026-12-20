package com.savedex.core.data.scan

import com.savedex.core.domain.Emulator
import com.savedex.core.domain.RealPaths
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SaveEditor
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** A file that looks like a save by place and name; not yet opened. */
data class SaveCandidate(
    val emulator: Emulator,
    val fileName: String,
    val sizeBytes: Long,
    val lastModifiedEpochMillis: Long,
    val realPath: String,
)

interface SaveCandidateSource {
    fun candidates(): List<SaveCandidate>
}

/** A save SaveDex recognised, ready to register. */
data class DetectedSave(
    val emulator: Emulator,
    val fileName: String,
    val sizeBytes: Long,
    val lastModifiedEpochMillis: Long,
    val realPath: String,
    val contents: SaveContents,
)

/** Finds the saves on the device that the save editor actually recognises, newest first. */
class SaveScanner @Inject constructor(
    private val source: SaveCandidateSource,
    private val realSaveAccess: RealSaveAccess,
    private val saveEditor: SaveEditor,
) {
    suspend fun scan(): List<DetectedSave> = withContext(Dispatchers.IO) {
        source.candidates()
            .filter { it.sizeBytes in MIN_BYTES..MAX_BYTES }
            .map { it.copy(realPath = RealPaths.canonical(it.realPath)) }
            .distinctBy { it.realPath }
            .sortedByDescending { it.lastModifiedEpochMillis }
            .mapNotNull { detect(it) }
    }

    private suspend fun detect(candidate: SaveCandidate): DetectedSave? {
        currentCoroutineContext().ensureActive()
        return try {
            val bytes = realSaveAccess.read(candidate.realPath)
            val contents = bytes?.let { saveEditor.inspect(it) }
            contents?.let {
                DetectedSave(
                    emulator = candidate.emulator,
                    fileName = candidate.fileName,
                    sizeBytes = candidate.sizeBytes,
                    lastModifiedEpochMillis = candidate.lastModifiedEpochMillis,
                    realPath = candidate.realPath,
                    contents = it,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // One unreadable or broken file must not end the scan.
            null
        }
    }

    private companion object {
        const val MIN_BYTES = 8L * 1024
        const val MAX_BYTES = 16L * 1024 * 1024
    }
}
