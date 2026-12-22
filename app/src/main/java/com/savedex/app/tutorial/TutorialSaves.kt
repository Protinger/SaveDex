package com.savedex.app.tutorial

import android.content.Context
import com.savedex.app.AppDependencies
import com.savedex.core.domain.BankEntry
import com.savedex.core.domain.Emulator
import com.savedex.core.domain.Game
import com.savedex.core.domain.msg
import java.io.File
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.flow.first

/**
 * The two made-up games of the tour. They live in the app's private folder and go through the same code as real
 * ones, but the library shows either the examples or the user's games, never both.
 */
internal class TutorialSaves(private val deps: AppDependencies) {
    private class Example(val asset: String, val title: String)

    private val examples = listOf(
        Example("platino.sav", PLATINUM_TITLE),
        Example("heartgold.sav", HEARTGOLD_TITLE),
    )

    private val folder: File get() = folderOf(deps.context)

    fun isExample(game: Game): Boolean = isExamplePath(game.realPath, folder.path)

    /** Creates both games from scratch and returns their ids, the first one to open first. */
    suspend fun create(): List<String> {
        delete()
        folder.mkdirs()
        return examples.map { example ->
            val file = File(folder, example.asset)
            // Not ".gz": the packager would unpack it and drop the extension.
            deps.context.assets.open("tutorial/${example.asset}.gzip").use { input ->
                file.writeBytes(GZIPInputStream(input).readBytes())
            }
            val contents = checkNotNull(deps.inspectSave(file.path)) { "La partida de ejemplo no se pudo leer." }
            val game = deps.createGame(
                title = example.title,
                generation = contents.generation,
                sourceEmulator = Emulator.MELONDS,
                realPath = file.path,
            )
            deps.summaryStore.put(game.id, contents.copy(boxes = emptyList()))
            game.id
        }
    }

    /** Removes every trace: the games with their copies, what came to the bank from them, and the files. */
    suspend fun delete() {
        deps.bankRepository.observeEntries().first().filter(::isExample).forEach { deps.bankRepository.delete(it.id) }
        deps.saveRepository.observeGames().first().filter(::isExample).forEach { deps.deleteGame(it.id) }
        folder.deleteRecursively()
    }

    companion object {
        /** Stored as they are, like every game title; shown translated. */
        private val PLATINUM_TITLE = msg("Platino (ejemplo)")
        private val HEARTGOLD_TITLE = msg("HeartGold (ejemplo)")

        fun folderOf(context: Context): File = File(context.filesDir, "tutorial")

        /** Bank entries only remember the title of the game they came from. */
        fun isExample(entry: BankEntry): Boolean = isExampleTitle(entry.originGame)

        fun isExampleTitle(title: String): Boolean = title == PLATINUM_TITLE || title == HEARTGOLD_TITLE

        fun isExamplePath(path: String, folder: String): Boolean = path.startsWith("$folder${File.separator}")
    }
}
