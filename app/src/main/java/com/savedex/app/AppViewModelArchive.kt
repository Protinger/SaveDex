package com.savedex.app

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import androidx.lifecycle.viewModelScope
import com.savedex.app.audio.Sfx
import com.savedex.app.ui.screens.cloudErrorText
import com.savedex.app.ui.screens.formatDateTime
import com.savedex.app.ui.screens.friendlyStorageError
import com.savedex.core.data.archive.ArchiveReader
import com.savedex.core.data.archive.LibraryFiles
import com.savedex.core.data.backup.CloudBackup
import com.savedex.core.domain.tr
import com.savedex.core.domain.usecase.ImportLibraryUseCase
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ZIP = "application/zip"
private const val KEEP_ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION

/** The whole library in one ZIP: exported, shared, brought back, or kept in the user's cloud. */
abstract class ArchiveViewModelLayer(
    deps: AppDependencies,
    initialState: AppUiState,
) : TutorialViewModelLayer(deps, initialState) {

    init {
        viewModelScope.launch {
            deps.cloud.state.collect { cloud -> mutableState.update { it.copy(cloud = cloud) } }
        }
    }

    /** Games came from outside: the library needs their pictures and data. */
    protected abstract fun onLibraryImported()

    fun createZipIntent(name: String = deps.libraryFiles.suggestedName()): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(ZIP)
            .putExtra(Intent.EXTRA_TITLE, name)

    fun createCloudFileIntent(): Intent = createZipIntent("SaveDex.zip").addFlags(KEEP_ACCESS)

    /** Some clouds label a ZIP in their own way, so any file is offered; what it holds is checked later. */
    fun openZipIntent(): Intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").addFlags(KEEP_ACCESS)

    fun exportLibrary(target: Uri) = working(tr("Guardando todas las partidas…"), tr("No se pudo guardar el ZIP")) {
        val built = try {
            freshArchive().also { built ->
                check(deps.libraryFiles.copy(built.file, target)) { tr("La copia no se ha escrito bien. Vuelve a intentarlo.") }
            }
        } catch (e: Exception) {
            // The picker has already created the file; an empty or broken one would look like a copy.
            runCatching { DocumentsContract.deleteDocument(deps.context.contentResolver, target) }
            throw e
        } finally {
            withContext(Dispatchers.IO) { File(deps.context.cacheDir, LibraryFiles.EXPORTS).deleteRecursively() }
        }
        showInfo(tr("ZIP guardado"), builtText(built))
    }

    /** Builds the ZIP and hands [open] the intent that lets the user choose where to send it. */
    fun shareLibrary(open: (Intent) -> Unit) = working(tr("Guardando todas las partidas…"), tr("No se pudo guardar el ZIP")) {
        val built = freshArchive()
        val uri = FileProvider.getUriForFile(deps.context, "${deps.context.packageName}.roms", built.file)
        val send = Intent(Intent.ACTION_SEND).setType(ZIP).putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // The chooser only shows and passes on what its own clip carries.
        send.clipData = ClipData.newRawUri(built.file.name, uri)
        open(Intent.createChooser(send, tr("Enviar a otra app")))
    }

    fun reviewImport(source: Uri) = working(tr("Leyendo la copia…"), tr("No se pudo abrir la copia")) {
        val reader = deps.libraryFiles.open(source)
        val archive = reader.archive
        mutableState.update {
            it.copy(
                dialog = AppDialog.Confirm(
                    title = tr("Recuperar esta copia"),
                    message = tr(
                        "Es del {0} y tiene {1} partidas, {2} versiones y {3} Pokémon en el banco. Se añadirá lo que te " +
                            "falte. No se borra nada ni se tocan los archivos de los emuladores.",
                        formatDateTime(archive.createdAtEpochMillis), archive.games.size, archive.versionCount, archive.bank.size,
                    ),
                    confirmLabel = tr("Recuperar"),
                    onConfirm = {
                        dismissDialog()
                        import(reader)
                    },
                ),
            )
        }
        emitSfx(Sfx.Open)
    }

    private fun import(reader: ArchiveReader) = working(tr("Recuperando la copia…"), tr("No se pudo recuperar la copia")) {
        val report = reader.use { deps.libraryFiles.import(it) }
        onLibraryImported()
        showInfo(tr("Copia recuperada"), reportText(report))
    }

    fun connectCloud(file: Uri) = working(tr("Conectando…"), tr("No se pudo conectar")) {
        val report = deps.cloud.connect(file)
        if (report != null) onLibraryImported()
        withContext(Dispatchers.IO) { runCatching { deps.autoBackup() } }
        val outcome = deps.cloud.copy(force = true)
        val provider = deps.cloud.state.value.provider
        val result = when (outcome) {
            CloudBackup.Outcome.Failed -> tr("No se pudo hacer la primera copia. Se intentará otra vez en cuanto se pueda.")
            CloudBackup.Outcome.Copied -> tr("La primera copia ya está hecha. Desde ahora se actualiza sola cuando algo cambie.")
            else -> tr("Todavía no hay nada que guardar. La primera copia se hará cuando añadas alguna partida.")
        }
        if (outcome == CloudBackup.Outcome.Failed) deps.cloud.request()
        showInfo(tr("Conectado: {0}", provider), listOfNotNull(report?.let(::reportText), result).joinToString("\n\n"))
    }

    fun copyToCloud() = working(tr("Copiando a la nube…"), tr("No se pudo copiar a la nube")) {
        withContext(Dispatchers.IO) { runCatching { deps.autoBackup() } }
        when (deps.cloud.copy(force = true)) {
            CloudBackup.Outcome.Copied, CloudBackup.Outcome.UpToDate -> {
                emitSfx(Sfx.Success)
                showToast(tr("Copia en la nube al día"))
            }
            CloudBackup.Outcome.NotNow -> showToast(tr("Todavía no hay nada que guardar. Añade antes alguna partida."))
            CloudBackup.Outcome.Failed -> {
                deps.cloud.request()
                showError(tr("No se pudo copiar a la nube"), cloudErrorText(deps.cloud.state.value).orEmpty())
            }
        }
    }

    fun requestDisconnectCloud() {
        mutableState.update {
            it.copy(
                dialog = AppDialog.Confirm(
                    title = tr("Desconectar la nube"),
                    message = tr("SaveDex dejará de actualizar la copia. El archivo que ya está en la nube no se borra."),
                    confirmLabel = tr("Desconectar"),
                    onConfirm = {
                        dismissDialog()
                        viewModelScope.launch { deps.cloud.disconnect() }
                    },
                ),
            )
        }
        emitSfx(Sfx.Open)
    }

    /** Whatever changed while the app was open goes to the cloud when it is left. */
    fun onLeave() {
        viewModelScope.launch { runCatching { deps.cloud.request() } }
    }

    /** The live saves may be newer than their last version, so they are backed up first. */
    private suspend fun freshArchive(): LibraryFiles.Built {
        withContext(Dispatchers.IO) { runCatching { deps.autoBackup() } }
        return deps.libraryFiles.build()
    }

    private fun builtText(built: LibraryFiles.Built): String = listOfNotNull(
        tr("Están todas tus partidas, con {0} versiones, y el banco.", built.versions),
        built.skipped.takeIf { it > 0 }?.let { tr("{0} versiones antiguas no se han podido leer y no están.", it) },
    ).joinToString(" ")

    private fun reportText(report: ImportLibraryUseCase.Report): String {
        val nothing = report.games == 0 && report.versions == 0 && report.bank == 0
        return listOfNotNull(
            if (nothing && report.failed == 0) {
                tr("Ya lo tenías todo: no hacía falta añadir nada.")
            } else {
                tr("Añadido: {0} partidas, {1} versiones y {2} Pokémon del banco.", report.games, report.versions, report.bank)
            },
            report.failed.takeIf { it > 0 }?.let { tr("{0} elementos estaban dañados y no se han podido recuperar.", it) },
        ).joinToString(" ")
    }

    /** One of these at a time, behind the blocking overlay. */
    private fun working(message: String, failure: String, block: suspend () -> Unit) {
        if (current.busyMessage != null) return
        if (inTutorial) {
            showToast(tr("Termina antes el tutorial."))
            return
        }
        mutableState.update { it.copy(archiveBusy = message) }
        viewModelScope.launch {
            val result = runCatching { block() }
            mutableState.update { it.copy(archiveBusy = null) }
            result.onFailure { showError(failure, archiveErrorText(it)) }
        }
    }

    /** A missing file here is never a save, which is what the general text talks about. */
    private fun archiveErrorText(error: Throwable): String =
        if (error is FileNotFoundException) {
            tr("No se pudo abrir ese archivo. Comprueba la conexión y vuelve a intentarlo.")
        } else {
            friendlyStorageError(error)
        }
}
