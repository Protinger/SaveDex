package com.savedex.app.sprites

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.savedex.app.settings.AppSettings
import com.savedex.app.settings.SettingsStore
import com.savedex.app.ui.theme.RenderBudget
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private const val BASE_URL =
    "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/home/"
private const val MAX_SIDE_PX = 256
private const val MAX_DOWNLOAD_BYTES = 6 * 1024 * 1024
private const val PARALLEL_DOWNLOADS = 4
private const val MAX_CONSECUTIVE_FAILURES = 12
private const val MAX_MEMORY_BYTES = 48L * 1024 * 1024

/** Creature images, fetched at runtime and kept on disk; nothing is shipped with the app. */
@Singleton
class SpriteRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val settingsStore: SettingsStore,
) {
    /** Per-game sprites, badges and place pictures share the settings' cache size and "clear" button. */
    private val remoteFiles = RemoteFiles.get(context)

    private sealed interface Fetch {
        data class Loaded(val image: ImageBitmap) : Fetch
        data object Missing : Fetch
        data object Unavailable : Fetch
    }

    private val directory = File(context.filesDir, "sprites")
    private val missingFile = File(directory, "missing.txt")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val network = Semaphore(PARALLEL_DOWNLOADS)
    private val inFlight = ConcurrentHashMap<String, Deferred<Fetch>>()

    private val memory = object : LruCache<String, ImageBitmap>(
        RenderBudget.cacheBytes((Runtime.getRuntime().maxMemory() / 8).coerceAtMost(MAX_MEMORY_BYTES).toInt()),
    ) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    // Guards the files, the missing list, the byte count and the cache generation.
    private val diskLock = Any()
    private val missing: MutableSet<String> = ConcurrentHashMap.newKeySet()

    @Volatile
    private var generation = 0
    private var downloadJob: Job? = null

    private val _downloadState = MutableStateFlow(SpriteDownloadState())
    val downloadState: StateFlow<SpriteDownloadState> = _downloadState.asStateFlow()

    internal val settings: StateFlow<AppSettings> get() = settingsStore.settings

    private val indexed: Job = scope.launch {
        synchronized(diskLock) {
            runCatching { if (missingFile.isFile) missing.addAll(missingFile.readLines()) }
            val files = directory.listFiles().orEmpty()
            files.filter { it.name.endsWith(".tmp") }.forEach { it.delete() }
            val bytes = files.filter { it.name.endsWith(".webp") }.sumOf { it.length() } + remoteFiles.cachedBytes()
            _downloadState.update { it.copy(cachedBytes = bytes) }
        }
    }

    /** Lets go of every decoded picture; the files stay. */
    fun trim() = memory.evictAll()

    /** Memory-only lookup so an already loaded sprite is drawn on the first frame. */
    internal fun peek(key: SpriteKey): ImageBitmap? {
        for (path in SpriteForms.candidates(key)) {
            memory.get(path)?.let { return it }
            if (path !in missing) return null
        }
        return null
    }

    suspend fun load(key: SpriteKey): ImageBitmap? = withContext(Dispatchers.IO) {
        indexed.join()
        var online = settingsStore.settings.value.onlineSprites
        for (path in SpriteForms.candidates(key)) {
            memory.get(path)?.let { return@withContext it }
            when (val result = fetch(path, online)) {
                is Fetch.Loaded -> return@withContext result.image
                Fetch.Missing -> Unit
                // Don't wait for more timeouts; fallbacks can still come from disk.
                Fetch.Unavailable -> online = false
            }
        }
        null
    }

    private suspend fun fetch(path: String, online: Boolean): Fetch {
        readFromDisk(path)?.let { return Fetch.Loaded(it) }
        if (path in missing) return Fetch.Missing
        if (!online) return Fetch.Unavailable
        val request = inFlight.computeIfAbsent(path) {
            scope.async { network.withPermit { download(path) } }
        }
        request.invokeOnCompletion { inFlight.remove(path, request) }
        return request.await()
    }

    private fun fileFor(path: String) = File(directory, path.replace('/', '_') + ".webp")

    private fun readFromDisk(path: String): ImageBitmap? {
        val file = fileFor(path)
        if (!file.isFile) return null
        val bitmap = BitmapFactory.decodeFile(file.path)
        if (bitmap == null) {
            discard(file)
            return null
        }
        return bitmap.asImageBitmap().also { memory.put(path, it) }
    }

    private fun discard(file: File) {
        synchronized(diskLock) {
            val length = file.length()
            if (file.delete()) _downloadState.update { it.copy(cachedBytes = it.cachedBytes - length) }
        }
    }

    private fun download(path: String): Fetch {
        val startGeneration = generation
        var connection: HttpURLConnection? = null
        return try {
            connection = URL(BASE_URL + path).openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", "SaveDex")
            when (connection.responseCode) {
                HttpURLConnection.HTTP_OK -> {
                    val bytes = connection.inputStream.use { input ->
                        val buffer = ByteArrayOutputStream()
                        val chunk = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(chunk)
                            if (read < 0) break
                            buffer.write(chunk, 0, read)
                            if (buffer.size() > MAX_DOWNLOAD_BYTES) throw IOException("Image too large")
                        }
                        buffer.toByteArray()
                    }
                    val bitmap = decodeScaled(bytes) ?: return Fetch.Unavailable
                    store(path, bitmap, startGeneration)
                    val image = bitmap.asImageBitmap()
                    memory.put(path, image)
                    Fetch.Loaded(image)
                }
                HttpURLConnection.HTTP_NOT_FOUND -> {
                    rememberMissing(path, startGeneration)
                    Fetch.Missing
                }
                else -> Fetch.Unavailable
            }
        } catch (_: IOException) {
            Fetch.Unavailable
        } catch (_: RuntimeException) {
            Fetch.Unavailable
        } finally {
            connection?.disconnect()
        }
    }

    private fun decodeScaled(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE_PX) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null

        val longest = maxOf(decoded.width, decoded.height)
        if (longest <= MAX_SIDE_PX) return decoded
        val width = (decoded.width * MAX_SIDE_PX / longest).coerceAtLeast(1)
        val height = (decoded.height * MAX_SIDE_PX / longest).coerceAtLeast(1)
        return Bitmap.createScaledBitmap(decoded, width, height, true)
    }

    /** Write then rename, so a half-written file is never read. A full disk only costs the cache. */
    private fun store(path: String, bitmap: Bitmap, startGeneration: Int) {
        @Suppress("DEPRECATION")
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        val encoded = ByteArrayOutputStream()
        if (!bitmap.compress(format, 90, encoded)) return

        synchronized(diskLock) {
            if (generation != startGeneration) return
            val target = fileFor(path)
            val temp = File(directory, target.name + ".tmp")
            try {
                directory.mkdirs()
                temp.writeBytes(encoded.toByteArray())
                val previous = target.length()
                if (temp.renameTo(target)) {
                    _downloadState.update { it.copy(cachedBytes = it.cachedBytes - previous + target.length()) }
                }
            } catch (_: IOException) {
            } finally {
                temp.delete()
            }
        }
    }

    private fun rememberMissing(path: String, startGeneration: Int) {
        synchronized(diskLock) {
            if (generation != startGeneration || !missing.add(path)) return
            try {
                directory.mkdirs()
                missingFile.appendText("$path\n")
            } catch (_: IOException) {
            }
        }
    }

    /** Resumable: images already on disk or known to be absent are skipped. */
    fun downloadAll() {
        synchronized(this) {
            if (downloadJob?.isActive == true) return
            if (!settingsStore.settings.value.onlineSprites) return
            val paths = SpriteForms.downloadPaths()
            _downloadState.update { it.copy(running = true, done = 0, total = paths.size, failed = 0) }
            downloadJob = scope.launch {
                val self = coroutineContext[Job]
                try {
                    downloadEach(paths)
                } finally {
                    synchronized(this@SpriteRepository) {
                        if (downloadJob === self) _downloadState.update { it.copy(running = false) }
                    }
                }
            }
        }
    }

    private suspend fun downloadEach(paths: List<String>) = coroutineScope {
        indexed.join()
        val next = AtomicInteger()
        val failuresInRow = AtomicInteger()
        // One permit stays free for the sprites on screen.
        repeat(PARALLEL_DOWNLOADS - 1) {
            launch {
                while (failuresInRow.get() < MAX_CONSECUTIVE_FAILURES &&
                    settingsStore.settings.value.onlineSprites
                ) {
                    val path = paths.getOrNull(next.getAndIncrement()) ?: break
                    val cached = fileFor(path).isFile || path in missing
                    val ok = cached || fetch(path, online = true) != Fetch.Unavailable
                    ensureActive()
                    if (ok) failuresInRow.set(0) else failuresInRow.incrementAndGet()
                    _downloadState.update {
                        it.copy(done = it.done + 1, failed = it.failed + if (ok) 0 else 1)
                    }
                }
            }
        }
    }

    fun cancelDownload() {
        synchronized(this) {
            downloadJob?.cancel()
            downloadJob = null
            _downloadState.update { it.copy(running = false) }
        }
    }

    fun clearCache() {
        cancelDownload()
        scope.launch {
            indexed.join()
            synchronized(diskLock) {
                generation++
                directory.listFiles().orEmpty().forEach { it.delete() }
                missing.clear()
                memory.evictAll()
                remoteFiles.clear()
                val left = directory.listFiles().orEmpty().sumOf { it.length() }
                _downloadState.value = SpriteDownloadState(cachedBytes = left)
            }
        }
    }
}
