package com.savedex.core.domain.usecase

import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SaveEditor

/** Reads the emulator save at [realPath] and returns its parsed contents, or null if missing or unrecognised. */
class InspectSaveUseCase(
    private val realSaveAccess: RealSaveAccess,
    private val saveEditor: SaveEditor,
) {
    suspend operator fun invoke(realPath: String): SaveContents? {
        val bytes = realSaveAccess.read(realPath) ?: return null
        return saveEditor.inspect(bytes)
    }
}
