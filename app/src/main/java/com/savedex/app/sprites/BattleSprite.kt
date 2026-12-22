package com.savedex.app.sprites

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.savedex.app.ui.theme.LocalReduceMotion
import com.savedex.app.ui.theme.RenderBudget
import com.savedex.app.ui.theme.rememberAmbientSeconds
import com.savedex.core.domain.PokemonInfo
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Decoded battle picture: one frame for PNG, several for GIF. */
internal class BattleImage(
    val width: Int,
    val height: Int,
    val frames: List<ImageBitmap>,
    val delaysMs: IntArray,
    val smooth: Boolean = false,
    /** Side of the canvas the game drew this picture on; says how big the creature is next to others. */
    val canvasSide: Int = maxOf(width, height),
) {
    val animated: Boolean get() = frames.size > 1
    val totalMs: Int = delaysMs.sum()
    val bytes: Int = width * height * 4 * frames.size

    fun frameAt(millis: Long): Int {
        if (!animated || totalMs <= 0) return 0
        var left = millis.mod(totalMs.toLong()).toInt()
        for (i in delaysMs.indices) {
            if (left < delaysMs[i]) return i
            left -= delaysMs[i]
        }
        return frames.lastIndex
    }
}

/**
 * Loads battle pictures: raw files from [RemoteFiles], decoding on a background dispatcher, results in a
 * byte-bounded LRU. A request is keyed by its candidate list; concurrent requests (a sprite and a prefetch) share one
 * job, and a list whose every file is missing is remembered.
 */
internal object BattleImages {
    private const val CACHE_BYTES = 24 * 1024 * 1024
    private val cache = object : LruCache<String, BattleImage>(RenderBudget.cacheBytes(CACHE_BYTES)) {
        override fun sizeOf(key: String, value: BattleImage): Int = value.bytes
    }
    private val absent: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val inFlight = ConcurrentHashMap<String, Deferred<BattleImage?>>()
    private val decoding = Semaphore(2)

    fun keyOf(urls: List<String>): String = urls.joinToString("|")

    fun peek(key: String): BattleImage? = cache.get(key)

    fun trim() = cache.evictAll()

    fun isAbsent(key: String): Boolean = key in absent

    suspend fun load(context: Context, urls: List<String>, online: Boolean): BattleImage? {
        val key = keyOf(urls)
        peek(key)?.let { return it }
        if (key in absent) return null
        val job = inFlight[key] ?: run {
            val created = scope.async(start = CoroutineStart.LAZY) { fetch(context, key, urls, online) }
            val existing = inFlight.putIfAbsent(key, created)
            if (existing != null) {
                created.cancel()
                existing
            } else {
                created.invokeOnCompletion { inFlight.remove(key, created) }
                created.start()
                created
            }
        }
        return job.await()
    }

    /** Warms the cache in the background; the focused creature's picture is usually the next one asked for. */
    fun prefetch(context: Context, requests: Collection<List<String>>, online: Boolean) {
        val app = context.applicationContext
        for (urls in requests) {
            val key = keyOf(urls)
            if (urls.isEmpty() || cache.get(key) != null || key in absent || inFlight.containsKey(key)) continue
            scope.launch { load(app, urls, online) }
        }
    }

    private suspend fun fetch(context: Context, key: String, urls: List<String>, online: Boolean): BattleImage? {
        val files = RemoteFiles.get(context)
        // A network failure stops the search so it is retried later, not skipped for a worse picture.
        val pick = firstAvailable(
            urls = urls,
            stopOnTrouble = true,
            fetch = { files.get(it, online) },
            decode = { url, bytes -> decoding.withPermit { decode(url, bytes) } },
        )
        return when (pick) {
            is Pick.Found -> pick.value.also { synchronized(cache) { cache.put(key, it) } }
            Pick.Missing -> null.also { absent.add(key) }
            Pick.Unavailable -> null
        }
    }

    private fun decode(url: String, bytes: ByteArray): BattleImage? {
        if (BattleSprites.isGif(url)) {
            val gif = GifDecoder.decode(bytes) ?: return null
            val frames = trim(gif.frames.map { BoxIconPixels.Picture(gif.width, gif.height, it) })
            val first = frames.first()
            return BattleImage(
                first.width,
                first.height,
                frames.map { Bitmap.createBitmap(it.pixels, it.width, it.height, Bitmap.Config.ARGB_8888).asImageBitmap() },
                gif.delaysMs,
                // The GIFs come cropped to each creature, so the size of the original canvas is a constant.
                canvasSide = GEN5_CANVAS,
            )
        }
        val options = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val crop = BattleSprites.cropFor(url)
        val x = crop?.x ?: 0
        val y = crop?.y ?: 0
        val width = minOf(crop?.width ?: bitmap.width, bitmap.width - x)
        val height = minOf(crop?.height ?: bitmap.height, bitmap.height - y)
        if (width <= 0 || height <= 0) return null
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, x, y, width, height)
        BattlePixels.clearEdgeBackdrop(pixels, width, height)
        val picture = trim(listOf(BoxIconPixels.Picture(width, height, pixels))).first()
        val clean = Bitmap.createBitmap(picture.pixels, picture.width, picture.height, Bitmap.Config.ARGB_8888)
        return BattleImage(picture.width, picture.height, listOf(clean.asImageBitmap()), intArrayOf(0), BattleSprites.isSmooth(url), maxOf(width, height))
    }

    /** Drops the empty frame around the creature: [BattlePixels.scaleFor] decides its size from what is left. */
    private fun trim(frames: List<BoxIconPixels.Picture>): List<BoxIconPixels.Picture> =
        BoxIconPixels.trimToContent(frames, minSide = 1)
}

/** Battle picture candidates for [info] in game [gameCode]: eggs use the game's egg, others the species sprite. */
internal fun battleUrls(info: PokemonInfo, gameCode: String?): List<String> =
    if (info.egg) {
        BattleSprites.eggCandidates(gameCode, info.species)
    } else {
        BattleSprites.candidates(gameCode, info.species, info.form, info.shiny, info.gender == 1)
    }

/** Preloads the battle pictures of [creatures] (the focused creature, the party) without blocking anything. */
@Composable
internal fun PrefetchBattleSprites(gameCode: String?, creatures: List<PokemonInfo>) {
    val context = LocalContext.current.applicationContext
    val online by rememberOnlineSprites()
    LaunchedEffect(gameCode, creatures, online) {
        val requests = withContext(Dispatchers.Default) {
            creatures.map { battleUrls(it, gameCode) }.filter { it.isNotEmpty() }.distinct()
        }
        BattleImages.prefetch(context, requests, online)
    }
}

/** An egg is small next to a grown creature, and its picture fills the canvas. */
internal const val EGG_SHARE = 0.68f

/** Side of the canvas Gen 5 draws its battle sprites on. */
private const val GEN5_CANVAS = 96

/**
 * The battle front sprite a Gen 1-5 game shows for [info], taken from the game [gameCode] it lives in. Gen 1-4 are
 * still PNGs, Gen 5 animates its GIF on the shared ambient clock. While loading, offline, when the file does not
 * exist, for eggs, for Gen 6+ and for creatures outside a game, the HOME picture is shown exactly as before.
 */
@Composable
internal fun BattleCreatureSprite(
    info: PokemonInfo,
    gameCode: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val urls = remember(gameCode, info.species, info.form, info.shiny, info.gender, info.egg) { battleUrls(info, gameCode) }
    if (urls.isEmpty()) {
        HomeFallback(info, modifier, contentDescription)
        return
    }

    val key = remember(urls) { BattleImages.keyOf(urls) }
    val context = LocalContext.current.applicationContext
    val online by rememberOnlineSprites()
    var image by remember(key) { mutableStateOf(BattleImages.peek(key)) }
    var phase by remember(key) { mutableStateOf(initialPhase(image != null, BattleImages.isAbsent(key))) }
    LaunchedEffect(key, online) {
        if (image != null) return@LaunchedEffect
        val loaded = BattleImages.load(context, urls, online)
        image = loaded
        phase = phaseAfterLoad(loaded != null)
    }

    val shown = image
    if (shown == null) {
        // Nothing is drawn while the game's picture loads: HOME must never flash before it.
        if (phase == PicturePhase.Fallback) HomeFallback(info, modifier, contentDescription) else Spacer(modifier)
        return
    }

    val described = if (contentDescription == null) {
        modifier
    } else {
        modifier.semantics {
            this.contentDescription = contentDescription
            role = Role.Image
        }
    }
    val running = shown.animated && !LocalReduceMotion.current
    val seconds = rememberAmbientSeconds(running)
    val current = remember(shown, seconds) { derivedStateOf { shown.frameAt((seconds.floatValue * 1000f).toLong()) } }
    val smooth = shown.smooth
    Box(described, contentAlignment = Alignment.Center) {
        // Its own layer, and the frame is read inside: a new one draws the creature and nothing else.
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val frame = if (running) current.value else 0
            val scale = BattlePixels.scaleFor(shown.width, shown.height, shown.canvasSide, size.width, size.height) *
                if (info.egg) EGG_SHARE else 1f
            if (scale <= 0f) return@Canvas
            val drawW = (shown.width * scale).roundToInt()
            val drawH = (shown.height * scale).roundToInt()
            val left = ((size.width - drawW) / 2f).roundToInt()
            // Every game's creatures stand on the same line.
            val top = (size.height * 0.97f - drawH).roundToInt().coerceAtLeast(0)
            drawImage(
                image = shown.frames[frame],
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(shown.width, shown.height),
                dstOffset = IntOffset(left, top),
                dstSize = IntSize(drawW, drawH),
                filterQuality = if (smooth) FilterQuality.Medium else FilterQuality.None,
            )
        }
    }
}

@Composable
private fun HomeFallback(info: PokemonInfo, modifier: Modifier, contentDescription: String?) {
    PokemonSprite(
        species = info.species,
        form = info.form,
        shiny = info.shiny,
        female = info.gender == 1,
        modifier = modifier,
        isEgg = info.egg,
        contentDescription = contentDescription,
    )
}
