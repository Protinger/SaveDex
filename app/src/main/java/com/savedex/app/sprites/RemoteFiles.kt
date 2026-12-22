package com.savedex.app.sprites

import android.content.Context
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private const val MAX_BYTES = 8 * 1024 * 1024
private const val PARALLEL = 4

/**
 * Raw files (images, palettes) fetched at runtime and kept on disk as downloaded, keyed by URL. Nothing of the
 * games is shipped with the app: per-game sprites, badges, place pictures and palettes all come through here.
 * A 404 is remembered so it is not asked for again; other failures are retried on the next request.
 */
class RemoteFiles private constructor(context: Context) {
    sealed interface Result {
        class Loaded(val bytes: ByteArray) : Result
        data object Missing : Result
        data object Unavailable : Result
    }

    val directory = File(context.filesDir, "remote")
    private val missingFile = File(directory, "missing.txt")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val network = Semaphore(PARALLEL)
    private val inFlight = ConcurrentHashMap<String, Deferred<Result>>()
    private val missing: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val lock = Any()

    init {
        runCatching { if (missingFile.isFile) missing.addAll(missingFile.readLines()) }
        directory.listFiles().orEmpty().filter { it.name.endsWith(".tmp") }.forEach { it.delete() }
    }

    fun isCached(url: String): Boolean = fileFor(url).isFile

    /** Disk first; the network only when [online]. */
    suspend fun get(url: String, online: Boolean): Result = withContext(Dispatchers.IO) {
        val file = fileFor(url)
        if (file.isFile) return@withContext runCatching { Result.Loaded(file.readBytes()) }.getOrElse { Result.Unavailable }
        if (url in missing) return@withContext Result.Missing
        if (!online) return@withContext Result.Unavailable
        val request = inFlight.computeIfAbsent(url) { scope.async { network.withPermit { download(url) } } }
        request.invokeOnCompletion { inFlight.remove(url, request) }
        request.await()
    }

    suspend fun bytes(url: String, online: Boolean): ByteArray? = (get(url, online) as? Result.Loaded)?.bytes

    fun cachedBytes(): Long = directory.listFiles().orEmpty().sumOf { it.length() }

    fun clear() {
        synchronized(lock) {
            directory.listFiles().orEmpty().forEach { it.delete() }
            missing.clear()
        }
    }

    private fun fileFor(url: String): File = File(directory, sha1(url) + ".bin")

    private fun download(url: String): Result {
        var connection: HttpURLConnection? = null
        return try {
            connection = URL(url).openConnection() as HttpURLConnection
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
                            if (buffer.size() > MAX_BYTES) throw IOException("File too large")
                        }
                        buffer.toByteArray()
                    }
                    store(url, bytes)
                    Result.Loaded(bytes)
                }
                HttpURLConnection.HTTP_NOT_FOUND, HttpURLConnection.HTTP_GONE -> {
                    rememberMissing(url)
                    Result.Missing
                }
                else -> Result.Unavailable
            }
        } catch (_: IOException) {
            Result.Unavailable
        } catch (_: RuntimeException) {
            Result.Unavailable
        } finally {
            connection?.disconnect()
        }
    }

    /** Write then rename, so a half-written file is never read. */
    private fun store(url: String, bytes: ByteArray) {
        synchronized(lock) {
            val target = fileFor(url)
            val temp = File(directory, target.name + ".tmp")
            try {
                directory.mkdirs()
                temp.writeBytes(bytes)
                temp.renameTo(target)
            } catch (_: IOException) {
            } finally {
                temp.delete()
            }
        }
    }

    private fun rememberMissing(url: String) {
        synchronized(lock) {
            if (!missing.add(url)) return
            try {
                directory.mkdirs()
                missingFile.appendText("$url\n")
            } catch (_: IOException) {
            }
        }
    }

    companion object {
        @Volatile
        private var instance: RemoteFiles? = null

        fun get(context: Context): RemoteFiles = instance ?: synchronized(this) {
            instance ?: RemoteFiles(context.applicationContext).also { instance = it }
        }

        private fun sha1(text: String): String =
            MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}

/** WikiDex serves every file at a path derived from the MD5 of its name, so no API call is needed. */
object WikiDex {
    fun url(fileName: String): String = mediaWikiUrl("https://images.wikidexcdn.net/mwuploads/wikidex/", fileName)
}

/** PokéWiki (German) files, at the same kind of address. */
object PokeWiki {
    fun url(fileName: String): String = mediaWikiUrl("https://www.pokewiki.de/images/", fileName)
}

private fun mediaWikiUrl(root: String, fileName: String): String {
    val name = fileName.trim().replace(' ', '_')
    val hash = MessageDigest.getInstance("MD5").digest(name.toByteArray()).joinToString("") { "%02x".format(it) }
    return root + hash[0] + "/" + hash.substring(0, 2) + "/" + java.net.URLEncoder.encode(name, "UTF-8")
        .replace("+", "%20").replace("%2F", "/")
}
