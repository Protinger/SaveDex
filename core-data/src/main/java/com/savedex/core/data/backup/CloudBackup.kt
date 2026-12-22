package com.savedex.core.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.savedex.core.data.archive.ArchiveFile
import com.savedex.core.data.archive.LibraryFiles
import com.savedex.core.domain.LibraryArchive
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.tr
import com.savedex.core.domain.usecase.ImportLibraryUseCase
import com.savedex.core.domain.usecase.SnapshotLibraryUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class CloudError {
    /** The permission or the file is gone: only connecting again helps. */
    NoAccess,

    /** No connection, no space, the provider failed… It is tried again. */
    Failed,
}

/** The cloud file SaveDex keeps up to date, if any. */
data class CloudState(
    val uri: String? = null,
    /** The app the file lives in ("Drive"). */
    val provider: String = "",
    val fileName: String = "",
    /** The file is on the device itself, so it does not survive it. */
    val local: Boolean = false,
    val copiedAt: Long = 0L,
    val size: Long = 0L,
    /** False when the provider took the last copy but would not give it back to compare. */
    val verified: Boolean = true,
    val error: CloudError? = null,
    val copying: Boolean = false,
) {
    val connected: Boolean get() = uri != null
}

/**
 * Keeps one ZIP of the library in a document the user picked once, in whichever cloud app offers it through the
 * system's file picker. That app uploads it with its own account, so SaveDex needs neither passwords nor keys.
 */
@Singleton
class CloudBackup @Inject constructor(
    @ApplicationContext private val context: Context,
    private val snapshot: SnapshotLibraryUseCase,
    private val files: LibraryFiles,
    private val backupStore: SaveBackupStore,
) {
    enum class Outcome { Copied, UpToDate, NotNow, Failed }

    private val prefs = context.getSharedPreferences("savedex_cloud", Context.MODE_PRIVATE)
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow(load())
    val state: StateFlow<CloudState> = mutableState.asStateFlow()

    /**
     * Starts using [uri]. A copy already in it is added to the library first, so connecting to the file of an earlier
     * install never loses it; any other content is refused instead of overwritten.
     */
    suspend fun connect(uri: Uri): ImportLibraryUseCase.Report? = mutex.withLock {
        withContext(Dispatchers.IO) {
            val found = describe(uri)
            if (!found.writable) {
                throw IOException(tr("{0} no deja que otras apps guarden en él. Usa «Enviar a otra app».", found.provider))
            }
            val report = if (isEmpty(uri)) null else files.open(uri).use { files.import(it) }
            try {
                context.contentResolver.takePersistableUriPermission(uri, READ_WRITE)
            } catch (e: SecurityException) {
                throw IOException(tr("{0} no deja que otras apps guarden en él. Usa «Enviar a otra app».", found.provider), e)
            }
            mutableState.value.uri?.takeIf { it != uri.toString() }?.let(::release)
            save(CloudState(uri = uri.toString(), provider = found.provider, fileName = found.name, local = found.local), null)
            report
        }
    }

    /** Stops using the file. What is in the cloud stays there. */
    suspend fun disconnect() = mutex.withLock {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        mutableState.value.uri?.let(::release)
        save(CloudState(), null)
    }

    /** Asks for a copy as soon as there is Wi-Fi. Cheap to call often: nothing is sent unless something changed. */
    suspend fun request() = withContext(Dispatchers.IO) {
        val state = mutableState.value
        if (!state.connected || state.error == CloudError.NoAccess) return@withContext
        val manager = WorkManager.getInstance(context)
        val waiting = manager.getWorkInfosForUniqueWork(WORK_NAME).get()
            .any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED }
        if (waiting) return@withContext
        val network = if (state.local) NetworkType.NOT_REQUIRED else NetworkType.UNMETERED
        val request = OneTimeWorkRequestBuilder<CloudBackupWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        // One already running may have missed the latest change, so this one goes after it.
        manager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /** Copies now if the library changed since the last copy, or always with [force]. Never throws. */
    suspend fun copy(force: Boolean): Outcome = mutex.withLock {
        val before = mutableState.value
        val uri = before.uri ?: return@withLock Outcome.NotNow
        // Once started it goes on to the end: half a file in the cloud is worse than none.
        withContext(Dispatchers.IO + NonCancellable) {
            mutableState.value = before.copy(copying = true)
            val file = File(context.cacheDir, "cloud.zip")
            try {
                val archive = snapshot(AUTOMATIC_PER_SLOT)
                if (!isWorthCopying(archive)) {
                    mutableState.value = before
                    return@withContext Outcome.NotNow
                }
                val fingerprint = archive.fingerprint()
                if (!force && before.error == null && fingerprint == prefs.getString(KEY_FINGERPRINT, null)) {
                    mutableState.value = before
                    return@withContext Outcome.UpToDate
                }
                ArchiveFile.write(archive, file) { backupStore.read(it.backupPath) }
                val verified = files.copy(file, Uri.parse(uri))
                save(
                    before.copy(
                        copiedAt = System.currentTimeMillis(),
                        size = file.length(),
                        verified = verified,
                        error = null,
                        copying = false,
                    ),
                    fingerprint,
                )
                Outcome.Copied
            } catch (e: Exception) {
                val gone = e is SecurityException || e is FileNotFoundException && !hasAccess(uri)
                save(before.copy(error = if (gone) CloudError.NoAccess else CloudError.Failed), null)
                Outcome.Failed
            } finally {
                file.delete()
            }
        }
    }

    /**
     * An empty library must never replace a good copy, and the example games of the tutorial, the only ones kept in the
     * app's own folder, are not the user's.
     */
    private fun isWorthCopying(archive: LibraryArchive): Boolean =
        (archive.games.isNotEmpty() || archive.bank.isNotEmpty()) &&
            archive.games.none { it.game.realPath.startsWith(context.filesDir.path) }

    private class Description(val name: String, val provider: String, val writable: Boolean, val local: Boolean)

    private fun describe(uri: Uri): Description {
        var name = ""
        var flags = 0
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val flagsColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)
                if (nameColumn >= 0) name = cursor.getString(nameColumn).orEmpty()
                if (flagsColumn >= 0) flags = cursor.getInt(flagsColumn)
            }
        }
        val authority = uri.authority.orEmpty()
        val provider = context.packageManager.resolveContentProvider(authority, 0)
            ?.applicationInfo?.loadLabel(context.packageManager)?.toString()
        return Description(
            name = name.ifEmpty { "SaveDex.zip" },
            provider = provider ?: tr("Esa nube"),
            writable = flags and DocumentsContract.Document.FLAG_SUPPORTS_WRITE != 0,
            local = authority in LOCAL_AUTHORITIES,
        )
    }

    private fun isEmpty(uri: Uri): Boolean =
        (context.contentResolver.openInputStream(uri) ?: throw IOException("No stream for $uri")).use { it.read() < 0 }

    private fun hasAccess(uri: String): Boolean = context.contentResolver.persistedUriPermissions
        .any { it.uri.toString() == uri && it.isWritePermission }

    private fun release(uri: String) {
        runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(uri), READ_WRITE) }
    }

    private fun load(): CloudState {
        val uri = prefs.getString("uri", null) ?: return CloudState()
        return CloudState(
            uri = uri,
            provider = prefs.getString("provider", "").orEmpty(),
            fileName = prefs.getString("file", "").orEmpty(),
            local = prefs.getBoolean("local", false),
            copiedAt = prefs.getLong("copied_at", 0L),
            size = prefs.getLong("size", 0L),
            verified = prefs.getBoolean("verified", true),
            error = CloudError.entries.firstOrNull { it.name == prefs.getString("error", null) },
        )
    }

    private fun save(state: CloudState, fingerprint: String?) {
        prefs.edit().clear().apply {
            if (state.uri != null) {
                putString("uri", state.uri)
                putString("provider", state.provider)
                putString("file", state.fileName)
                putBoolean("local", state.local)
                putLong("copied_at", state.copiedAt)
                putLong("size", state.size)
                putBoolean("verified", state.verified)
                putString("error", state.error?.name)
                putString(KEY_FINGERPRINT, fingerprint)
            }
        }.apply()
        mutableState.value = state
    }

    companion object {
        /** Automatic versions of each slot that go to the cloud, to keep the upload small. The user's own all go. */
        const val AUTOMATIC_PER_SLOT = 5
        private const val WORK_NAME = "savedex-cloud-backup"
        private const val KEY_FINGERPRINT = "fingerprint"
        private const val READ_WRITE = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        private val LOCAL_AUTHORITIES = setOf(
            "com.android.externalstorage.documents",
            "com.android.providers.downloads.documents",
            "com.android.providers.media.documents",
        )
    }
}
