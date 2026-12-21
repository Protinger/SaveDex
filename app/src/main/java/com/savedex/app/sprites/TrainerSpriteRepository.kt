package com.savedex.app.sprites

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
import kotlinx.coroutines.withContext

private const val MAX_DOWNLOAD_BYTES = 2 * 1024 * 1024
private const val RETRY_AFTER_FAILURE_MS = 60_000L

/** Equal-sized frames of one walk cycle: stand, step, stand, step. */
internal class TrainerWalkFrames(val images: List<ImageBitmap>) {
    val width: Int get() = images[0].width
    val height: Int get() = images[0].height

    companion object {
        fun of(width: Int, height: Int, frames: List<IntArray>): TrainerWalkFrames = TrainerWalkFrames(
            frames.map { Bitmap.createBitmap(it, width, height, Bitmap.Config.ARGB_8888).asImageBitmap() },
        )
    }
}

internal val LocalTrainerSpriteRepository = staticCompositionLocalOf<TrainerSpriteRepository?> { null }

/** Player sprite sheets, fetched at runtime and kept in the cache directory; nothing is shipped with the app. */
internal class TrainerSpriteRepository private constructor(context: Context) {
    private val directory = File(context.cacheDir, "trainer_sprites")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val memory = ConcurrentHashMap<String, TrainerWalkFrames>()
    private val inFlight = ConcurrentHashMap<String, Deferred<TrainerWalkFrames?>>()
    private val failedAt = ConcurrentHashMap<String, Long>()

    /** Memory-only lookup so an already loaded walker is drawn on the first frame. */
    fun peek(sheet: TrainerSheet): TrainerWalkFrames? = memory[sheet.key]

    /** Null when the sheet is neither on disk nor downloadable (offline, or the download was refused). */
    suspend fun load(sheet: TrainerSheet, online: Boolean): TrainerWalkFrames? = withContext(Dispatchers.IO) {
        memory[sheet.key]?.let { return@withContext it }
        val request = inFlight.computeIfAbsent(sheet.key) { scope.async { produce(sheet, online) } }
        request.invokeOnCompletion { inFlight.remove(sheet.key, request) }
        request.await()
    }

    private fun produce(sheet: TrainerSheet, online: Boolean): TrainerWalkFrames? {
        val file = fileFor(sheet.url)
        if (file.isFile) {
            val frames = try {
                process(sheet, file.readBytes())
            } catch (_: IOException) {
                null
            }
            if (frames != null) return remember(sheet, frames)
            file.delete()
        }
        if (!online) return null
        val failed = failedAt[sheet.url]
        if (failed != null && System.currentTimeMillis() - failed < RETRY_AFTER_FAILURE_MS) return null

        val bytes = download(sheet.url)
        val frames = bytes?.let { process(sheet, it) }
        if (bytes == null || frames == null) {
            failedAt[sheet.url] = System.currentTimeMillis()
            return null
        }
        failedAt.remove(sheet.url)
        store(file, bytes)
        return remember(sheet, frames)
    }

    private fun remember(sheet: TrainerSheet, frames: TrainerWalkFrames): TrainerWalkFrames {
        memory[sheet.key] = frames
        return frames
    }

    private fun fileFor(url: String): File {
        val digest = MessageDigest.getInstance("SHA-1").digest(url.toByteArray())
        return File(directory, digest.joinToString("") { "%02x".format(it) } + ".png")
    }

    private fun process(sheet: TrainerSheet, bytes: ByteArray): TrainerWalkFrames? {
        if (sheet.decode == SheetDecode.Gif) {
            val gif = GifDecoder.decode(bytes) ?: return null
            val cut = TrainerPixels.cutGif(sheet, gif) ?: return null
            return TrainerWalkFrames.of(cut.width, cut.height, cut.frames)
        }
        val options = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val cut = TrainerPixels.cut(sheet, bitmap.width, bitmap.height, pixels) ?: return null
        return TrainerWalkFrames.of(cut.width, cut.height, cut.frames)
    }

    private fun download(url: String): ByteArray? {
        var connection: HttpURLConnection? = null
        return try {
            connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", "SaveDex")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            connection.inputStream.use { input ->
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
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    /** Write then rename, so a half-written file is never read. A full disk only costs the cache. */
    private fun store(target: File, bytes: ByteArray) {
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

    companion object {
        @Volatile
        private var instance: TrainerSpriteRepository? = null

        fun get(context: Context): TrainerSpriteRepository = instance ?: synchronized(this) {
            instance ?: TrainerSpriteRepository(context.applicationContext).also { instance = it }
        }
    }
}
