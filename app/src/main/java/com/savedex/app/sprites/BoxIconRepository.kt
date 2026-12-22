package com.savedex.app.sprites

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** The animation frames of one box icon, all the same size. Drawn nearest-neighbour by [BoxIcon]. */
internal class BoxIconFrames(val width: Int, val height: Int, val frames: List<ImageBitmap>) {
    val bytes: Int = width * height * 4 * frames.size
}

/**
 * Turns [BoxIconSource]s into bitmaps: raw files come from [RemoteFiles] (disk cache, nothing bundled), pixels are
 * decoded and recoloured on a background dispatcher and kept in a byte-bounded in-memory LRU. A source whose every
 * picture is missing is remembered so the grid does not decode again; network trouble is not, so it is retried.
 * Concurrent requests for one source (a cell and a prefetch) share a single job.
 */
internal class BoxIconRepository private constructor(context: Context) {
    private val files = RemoteFiles.get(context)
    private val cache = object : LruCache<String, BoxIconFrames>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: BoxIconFrames): Int = value.bytes
    }
    private val absent: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val inFlight = ConcurrentHashMap<String, Deferred<BoxIconFrames?>>()
    private val decoding = Semaphore(2)

    /** Memory only, safe to call while composing. */
    fun peek(source: BoxIconSource): BoxIconFrames? = synchronized(cache) { cache.get(source.key) }

    private fun trim() = cache.evictAll()

    fun isAbsent(source: BoxIconSource): Boolean = source.key in absent

    /** Null when nothing could be loaded (offline, missing or undecodable): the caller then shows HOME. */
    suspend fun load(source: BoxIconSource, online: Boolean): BoxIconFrames? {
        peek(source)?.let { return it }
        if (source.key in absent) return null
        val job = inFlight[source.key] ?: run {
            val created = scope.async(start = CoroutineStart.LAZY) { fetch(source, online) }
            val existing = inFlight.putIfAbsent(source.key, created)
            if (existing != null) {
                created.cancel()
                existing
            } else {
                created.invokeOnCompletion { inFlight.remove(source.key, created) }
                created.start()
                created
            }
        }
        return job.await()
    }

    /** Warms the cache in the background; sources already cached or known missing cost nothing. */
    fun prefetch(sources: Collection<BoxIconSource>, online: Boolean) {
        for (source in sources) {
            if (peek(source) != null || source.key in absent || inFlight.containsKey(source.key)) continue
            scope.launch { load(source, online) }
        }
    }

    private suspend fun fetch(source: BoxIconSource, online: Boolean): BoxIconFrames? {
        val pick = firstAvailable(
            urls = source.candidates.map { it.imageUrl },
            stopOnTrouble = false,
            fetch = { files.get(it, online) },
            decode = { url, bytes -> source.candidates.first { it.imageUrl == url }.let { decoding.withPermit { render(it, bytes, online) } } },
        )
        return when (pick) {
            is Pick.Found -> pick.value.also { synchronized(cache) { cache.put(source.key, it) } }
            Pick.Missing -> null.also { absent.add(source.key) }
            Pick.Unavailable -> null
        }
    }

    private suspend fun render(candidate: BoxIconCandidate, bytes: ByteArray, online: Boolean): BoxIconFrames? {
        val pictures: List<BoxIconPixels.Picture> = when (val recolour = candidate.recolour) {
            BoxRecolour.Photo -> photo(bytes)
            is BoxRecolour.Indexed -> {
                val png = BoxIconPixels.decodeIndexed(bytes) ?: return null
                val palette = files.bytes(recolour.url, online)?.let { BoxIconPixels.parseJasc(String(it, Charsets.UTF_8)) }
                    ?: return null
                val pixels = BoxIconPixels.recolourIndexed(png, palette, recolour.row, recolour.colours) ?: return null
                BoxIconPixels.stack(pixels, png.width, png.height, candidate.stackedFrames)
            }
            is BoxRecolour.GameBoy -> {
                val png = BoxIconPixels.decodeIndexed(bytes) ?: return null
                val pixels = BoxIconPixels.recolourGameBoy(png, recolour.colours) ?: return null
                BoxIconPixels.cut(pixels, png.width, recolour.crops, recolour.mirrorRight)
            }
            is BoxRecolour.Crystal -> {
                val png = BoxIconPixels.decodeIndexed(bytes) ?: return null
                val source = files.bytes(recolour.url, online) ?: return null
                val middle = if (recolour.fromRgbText) {
                    BoxIconPixels.parseRgbText(String(source, Charsets.UTF_8)).takeIf { it.size >= 2 }
                } else {
                    BoxIconPixels.decodeIndexed(source)?.let(BoxIconPixels::middleColours)
                } ?: return null
                val pixels = BoxIconPixels.recolourCrystal(png, middle) ?: return null
                BoxIconPixels.stack(pixels, png.width, png.height, candidate.stackedFrames)
            }
        }
        val raw = pictures.firstOrNull() ?: return null
        if (pictures.any { it.width != raw.width || it.height != raw.height }) return null
        val trimmed = BoxIconPixels.trimToContent(pictures)
        val first = trimmed.first()
        val bitmaps = trimmed.map { it.toBitmap() ?: return null }
        return BoxIconFrames(first.width, first.height, bitmaps)
    }

    private fun photo(bytes: ByteArray): List<BoxIconPixels.Picture> {
        val options = BitmapFactory.Options().apply { inScaled = false }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return emptyList()
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return listOf(BoxIconPixels.Picture(bitmap.width, bitmap.height, pixels))
    }

    private fun BoxIconPixels.Picture.toBitmap(): ImageBitmap? =
        runCatching { Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap() }.getOrNull()

    companion object {
        private const val CACHE_BYTES = 6 * 1024 * 1024

        @Volatile
        private var instance: BoxIconRepository? = null

        fun trimIfCreated() {
            instance?.trim()
        }

        fun get(context: Context): BoxIconRepository = instance ?: synchronized(this) {
            instance ?: BoxIconRepository(context.applicationContext).also { instance = it }
        }
    }
}
