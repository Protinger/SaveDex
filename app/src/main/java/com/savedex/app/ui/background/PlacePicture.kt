package com.savedex.app.ui.background

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.savedex.app.sprites.GameGroup
import com.savedex.app.sprites.LocalSpriteRepository
import com.savedex.app.sprites.RemoteFiles
import com.savedex.app.sprites.WikiDex
import com.savedex.app.ui.theme.LocalReduceMotion
import com.savedex.app.ui.theme.RenderBudget
import com.savedex.app.ui.theme.pingPong
import com.savedex.app.ui.theme.rememberAmbientSeconds
import com.savedex.app.ui.theme.toGraphicsMemory
import com.savedex.core.domain.SavePlace
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val TABLE = "places/wikidex.tsv"
private const val CACHE_BYTES = 40 * 1024 * 1024
private const val MAX_SIDE_PX = 1536
private const val MAX_SIDE_SAVING_PX = 1024
private const val FADE_MS = 360
private const val FIRST_RETRY_MS = 3_000L
private const val LAST_RETRY_MS = 100_000L
/** One direction of the slow pan: the picture drifts from one edge to the other in this many seconds. */
private const val PAN_HALF_PERIOD_SECONDS = 60f

/**
 * Name rules for the place pictures. Pure Kotlin, so it runs in unit tests without Android.
 *
 * The bridge builds names as "Centro Pokémon · X", "Tienda · X" and "Gimnasio · X" for interiors, and
 * "Ruta 4" or "Ruta 4 (2)" for everything else. The table keys interiors as "@centro", "@tienda" and
 * "@gimnasio:X", and everything else by its own name.
 */
object PlaceNames {
    const val CENTRE = "@centro"
    const val SHOP = "@tienda"
    const val GYM_PREFIX = "@gimnasio:"
    /** A view of the region, for a place with no picture or one the save does not name. */
    const val REGION = "@region"

    private const val CENTRE_NAME = "Centro Pokémon ·"
    private const val SHOP_NAME = "Tienda ·"
    private const val GYM_NAME = "Gimnasio ·"
    private val NUMERIC_SUFFIX = Regex("""\s+\(\d+\)$""")
    private val PARENTHETICAL_SUFFIX = Regex("""\s+\([^()]*\)$""")

    /** Trims, drops a numeric suffix such as " (2)" and capitalises the first letter, as the bridge does. */
    fun normalise(name: String): String =
        name.trim().replace(NUMERIC_SUFFIX, "").trim().replaceFirstChar { it.uppercaseChar() }

    /** Table keys to try, best first: the interior or gym picture, then the town, each with and without a trailing parenthetical. */
    fun candidates(place: String): List<String> {
        val name = normalise(place)
        val primary = when {
            name.startsWith(CENTRE_NAME) -> listOf(CENTRE, town(name, CENTRE_NAME))
            name.startsWith(SHOP_NAME) -> listOf(SHOP, town(name, SHOP_NAME))
            name.startsWith(GYM_NAME) -> town(name, GYM_NAME).let { listOf(GYM_PREFIX + it, it) }
            else -> listOf(name)
        }
        return primary
            .filter { it.isNotBlank() && it != GYM_PREFIX }
            .flatMap { listOf(it, it.replace(PARENTHETICAL_SUFFIX, "")) }
            .filter { it.isNotBlank() }
            .distinct()
    }

    /** Parses lines of "group|spanishName|file" into a map keyed by "group|spanishName". Blank lines are skipped. */
    fun parseTable(text: String): Map<String, String> {
        val table = LinkedHashMap<String, String>()
        text.lineSequence().filter { it.isNotBlank() }.forEach { line ->
            val cells = line.split('|')
            require(cells.size == 3) { "Bad place row: $line" }
            table.putIfAbsent(key(cells[0], cells[1]), cells[2])
        }
        return table
    }

    fun key(group: String, name: String): String = "$group|$name"

    /**
     * Where a table entry is downloaded from: "serebii:<path>" is a Serebii PokéEarth screenshot (in-game
     * pictures for the regions WikiDex lacks), anything else a WikiDex file name.
     */
    fun urlFor(file: String): String =
        if (file.startsWith(SEREBII_PREFIX)) SEREBII + file.removePrefix(SEREBII_PREFIX).trimStart('/') else WikiDex.url(file)

    private const val SEREBII_PREFIX = "serebii:"
    private const val SEREBII = "https://www.serebii.net/"

    private fun town(name: String, prefix: String): String = name.removePrefix(prefix).trim()
}

/** Picture lookup and decoding. The index is read once from assets; files come through [RemoteFiles]. */
object PlacePictures {
    private val bitmaps = object : LruCache<String, LoadedPlace>(RenderBudget.cacheBytes(CACHE_BYTES)) {
        override fun sizeOf(key: String, value: LoadedPlace): Int = value.image.width * value.image.height * 4
    }
    /** One at a time: several cards appear at once, and each full-size decode needs twice its size for a moment. */
    private val decoding = Mutex()

    fun trim() = bitmaps.evictAll()

    /** Memory only, so a picture seen before is there on the first frame. */
    internal fun peek(group: String, place: String): LoadedPlace? {
        val file = fileFor(group, place, index ?: return null) ?: return null
        return bitmaps.get(file)
    }
    @Volatile
    private var index: Map<String, String>? = null

    /** The WikiDex file name for a group and a place name, or null when no picture is known. */
    fun fileFor(group: String, place: String, table: Map<String, String>): String? =
        (PlaceNames.candidates(place) + PlaceNames.REGION).firstNotNullOfOrNull { table[PlaceNames.key(group, it)] }

    internal suspend fun load(context: Context, group: String, place: String, online: Boolean): LoadedPlace? =
        withContext(Dispatchers.IO) {
            val table = index ?: loadIndex(context).also { index = it }
            val file = fileFor(group, place, table) ?: return@withContext null
            bitmaps.get(file)?.let { return@withContext it }
            val bytes = RemoteFiles.get(context).bytes(PlaceNames.urlFor(file), online) ?: return@withContext null
            decoding.withLock {
                bitmaps.get(file)?.let { return@withLock it }
                val side = if (RenderBudget.littleMemory) MAX_SIDE_SAVING_PX else MAX_SIDE_PX
                val image = decodePicture(bytes, side, dsTopScreen = true) ?: return@withLock null
                LoadedPlace.of(file, image)?.also { bitmaps.put(file, it) }
            }
        }

    private fun loadIndex(context: Context): Map<String, String> =
        context.applicationContext.assets.open(TABLE).bufferedReader(Charsets.UTF_8).use { PlaceNames.parseTable(it.readText()) }
}

/**
 * A decoded place picture with its opacity mask (null when the picture has no alpha channel) and the colour used
 * to fill holes when too little of it is opaque. Plans are computed once per file and area aspect.
 */
internal class LoadedPlace private constructor(
    val image: ImageBitmap,
    private val mask: OpacityMask?,
    val edgeColor: Int?,
) {
    private val plans = ConcurrentHashMap<Int, CropPlan>()

    /** The crop for an area whose aspect rounds to [aspectKey]. Cheap after the first call; run it off the main thread. */
    fun planFor(aspectKey: Int): CropPlan {
        val m = mask ?: return CropPlan.Cover
        return plans.getOrPut(aspectKey) { PlaceOpacity.plan(m, PlaceOpacity.aspectOf(aspectKey)) }
    }

    companion object {
        /** Null when every pixel is transparent. Reads the pixels, so call it off the main thread. */
        fun of(file: String, image: ImageBitmap): LoadedPlace? {
            val bitmap = image.asAndroidBitmap()
            if (!bitmap.hasAlpha()) return LoadedPlace(image.toGraphicsMemory(), null, null)
            val w = bitmap.width
            val h = bitmap.height
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            val mask = PlaceOpacity.buildMask(pixels, w, h)
            if (mask.totalOpaque == 0) return null
            if (mask.fullyOpaque) return LoadedPlace(image.toGraphicsMemory(), null, null)
            return LoadedPlace(image.toGraphicsMemory(), mask, PlaceOpacity.dominantEdgeColor(pixels, w, h))
        }
    }
}

/** A picture together with the crop chosen for the current area, so a stale plan is never drawn with a new picture. */
private class PlannedPicture(val picture: LoadedPlace, val plan: CropPlan)

/** Which part of the picture goes where, in whole pixels. */
private data class Crop(val srcOffset: IntOffset, val srcSize: IntSize, val dstOffset: IntOffset, val dstSize: IntSize)

private fun cropFor(planned: PlannedPicture, area: IntSize, phase: Float): Crop {
    val image = planned.picture.image
    val plan = planned.plan
    if (plan is CropPlan.Window) {
        val src = PlaceOpacity.panWindow(plan.region, phase)
        return Crop(IntOffset(src.x, src.y), IntSize(src.width, src.height), IntOffset.Zero, area)
    }
    val scale = max(area.width.toFloat() / image.width, area.height.toFloat() / image.height)
    val drawnWidth = image.width * scale
    val drawnHeight = image.height * scale
    val freeX = (drawnWidth - area.width).coerceAtLeast(0f)
    val freeY = (drawnHeight - area.height).coerceAtLeast(0f)
    return Crop(
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(image.width, image.height),
        dstOffset = IntOffset((-freeX * phase).roundToInt(), (-freeY * phase).roundToInt()),
        dstSize = IntSize(drawnWidth.roundToInt(), drawnHeight.roundToInt()),
    )
}

/**
 * Decodes a picture, subsampling by powers of two only when its longest side is above [maxSide].
 * Shared by the place and badge pictures.
 */
internal fun decodePicture(bytes: ByteArray, maxSide: Int, dsTopScreen: Boolean = false): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
    // A DS screenshot with both screens stacked (256x384, or a whole multiple of it): keep the top one.
    if (dsTopScreen && isStackedDsShot(bounds.outWidth, bounds.outHeight)) {
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height / 2).asImageBitmap()
    }
    return bitmap.asImageBitmap()
}

/**
 * The place where a save was made, as a picture of the place (WikiDex), filling the area with a cover crop.
 * Until it arrives, and whenever it is offline or missing, nothing is drawn (the app background shows through),
 * and the picture fades in. Pixel maps are drawn nearest-neighbour. A very slow pan runs while [animate]
 * is set and reduced motion is off.
 */
@Composable
fun PlaceBackdrop(
    gameCode: String?,
    place: SavePlace?,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    fallbackSeed: String = "",
    /** The picture fills the whole window: once it is there, the background under it stops. */
    coversWindow: Boolean = false,
) {
    val context = LocalContext.current
    val online = LocalSpriteRepository.current?.settings?.collectAsState()?.value?.onlineSprites ?: true
    val reduceMotion = LocalReduceMotion.current
    val running = animate && !reduceMotion
    val time = rememberAmbientSeconds(running = running)
    val group = GameGroup.of(gameCode)?.name
    val placeName = place?.name
    val known = remember(group, placeName) { group?.let { PlacePictures.peek(it, placeName.orEmpty()) } }
    val picture by produceState(known, group, placeName, online) {
        value = known
        if (group == null || known != null) return@produceState
        value = PlacePictures.load(context, group, placeName.orEmpty(), online)
        // A download can fail with the connection asleep or busy: without this the card stayed bare until reopened.
        var wait = FIRST_RETRY_MS
        while (online && value == null && wait <= LAST_RETRY_MS) {
            delay(wait)
            value = PlacePictures.load(context, group, placeName.orEmpty(), online)
            wait *= 2
        }
    }
    val shown = picture
    // The crop depends on the aspect of the area, which differs between the save card, the header and the stage.
    var areaSize by remember { mutableStateOf(IntSize.Zero) }
    val aspectKey = if (areaSize.width > 0 && areaSize.height > 0) {
        PlaceOpacity.aspectKey(areaSize.width.toFloat() / areaSize.height)
    } else {
        0
    }
    val planned by produceState<PlannedPicture?>(null, shown, aspectKey) {
        if (shown == null || aspectKey == 0) {
            value = null
        } else {
            val plan = withContext(Dispatchers.Default) { shown.planFor(aspectKey) }
            value = PlannedPicture(shown, plan)
        }
    }
    val drawable = planned?.takeIf { it.picture === shown }
    val fade = remember(group, placeName) { Animatable(0f) }
    LaunchedEffect(drawable?.picture) {
        if (drawable == null) {
            fade.snapTo(0f)
        } else if (reduceMotion) {
            fade.snapTo(1f)
        } else {
            fade.animateTo(1f, tween(FADE_MS))
        }
    }

    val opaque = drawable != null && (drawable.plan !is CropPlan.Backfill || drawable.picture.edgeColor != null)
    if (coversWindow && opaque) CoverWindow { fade.value >= 1f }

    Box(modifier.fillMaxSize().clipToBounds().onSizeChanged { areaSize = it }) {
        if (drawable != null) {
            val image = drawable.picture.image
            // The pan moves by whole pixels and takes a minute to cross: most ticks leave the picture where it was,
            // and those draw nothing.
            val crop = remember(drawable, areaSize, running) {
                derivedStateOf { cropFor(drawable, areaSize, if (running) pingPong(time.floatValue, PAN_HALF_PERIOD_SECONDS) else 0.5f) }
            }
            Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }) {
                // Holes that are too big to crop around are filled with the picture's own edge colour.
                if (drawable.plan is CropPlan.Backfill) drawable.picture.edgeColor?.let { drawRect(Color(it)) }
                val now = crop.value
                drawImage(
                    image = image,
                    srcOffset = now.srcOffset,
                    srcSize = now.srcSize,
                    dstOffset = now.dstOffset,
                    dstSize = now.dstSize,
                    filterQuality = FilterQuality.None,
                )
            }
        }
        // Keeps text on top of the picture readable at the bottom edge.
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.45f)),
                    ),
                ),
        )
    }
}

/** True for a DS capture with both 256x192 screens stacked, at native size or a whole-number upscale. */
internal fun isStackedDsShot(width: Int, height: Int): Boolean =
    width > 0 && width % 256 == 0 && width <= 256 * 4 && height * 2 == width * 3
