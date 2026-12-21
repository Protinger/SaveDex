package com.savedex.app.sprites

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.savedex.app.ui.background.decodePicture
import com.savedex.app.ui.theme.SaveDexColors

private const val TABLE = "badges/wikidex.tsv"
private const val CACHE_BYTES = 32 * 1024 * 1024
private const val MAX_SIDE_PX = 512
/** Badges up to this side are sprites: drawn nearest-neighbour. Larger renders are scaled smoothly. */
private const val PIXEL_SPRITE_SIDE = 128

/** One WikiDex badge: its Spanish name and the file it is served from. */
data class BadgeEntry(val name: String, val file: String)

/** A badge ready to draw, with the Spanish name used as its accessibility description. */
internal class LoadedBadge(val name: String, val bitmap: ImageBitmap)

/**
 * Pure parsing and lookup of the badge table, so it runs in unit tests without Android.
 * Lines are `group|index|spanishName|file`.
 */
object BadgeNames {
    fun parse(text: String): Map<String, BadgeEntry> {
        val table = LinkedHashMap<String, BadgeEntry>()
        text.lineSequence().filter { it.isNotBlank() }.forEach { line ->
            val cells = line.split('|')
            require(cells.size == 4) { "Bad badge row: $line" }
            table.putIfAbsent(key(cells[0], cells[1].toInt()), BadgeEntry(cells[2], cells[3]))
        }
        return table
    }

    fun key(group: String, index: Int): String = "$group|$index"
}

/** Badge pictures: index from assets, files through [RemoteFiles], decoded images kept in a byte-bounded LRU. */
object BadgePictures {
    private val bitmaps = object : LruCache<String, ImageBitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    @Volatile
    private var table: Map<String, BadgeEntry>? = null

    /** The entry for a badge slot, or null for groups without rows (SM/USUM stamps, PLA, SV). */
    fun entry(context: Context, group: String, index: Int): BadgeEntry? =
        table(context)[BadgeNames.key(group, index)]

    /** Off the main thread: reads the table once, then the file and its decode. */
    internal suspend fun load(context: Context, group: String, index: Int, online: Boolean): LoadedBadge? =
        withContext(Dispatchers.IO) {
            val entry = entry(context, group, index) ?: return@withContext null
            val cached = bitmaps.get(entry.file)
            if (cached != null) return@withContext LoadedBadge(entry.name, cached)
            val files = RemoteFiles.get(context)
            val bytes = files.bytes(WikiDex.url(entry.file), online) ?: return@withContext null
            val decoded = decodePicture(bytes, MAX_SIDE_PX) ?: return@withContext null
            // Gen 3 badges are grey in the game: colour them from the official art, keeping the game's pixels.
            val bitmap = if (group in BadgeColouring.GREY_GROUPS) {
                files.bytes(WikiDex.url(BadgeColouring.artFile(entry.name)), online)
                    ?.let { colourWithArt(decoded, it) } ?: decoded
            } else {
                decoded
            }
            bitmaps.put(entry.file, bitmap)
            LoadedBadge(entry.name, bitmap)
        }

    private fun colourWithArt(sprite: ImageBitmap, artBytes: ByteArray): ImageBitmap? = runCatching {
        val base = sprite.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val w = base.width
        val h = base.height
        val pixels = IntArray(w * h).also { base.getPixels(it, 0, w, 0, 0, w, h) }
        val bounds = BadgeColouring.opaqueBounds(pixels, w, h) ?: return@runCatching null
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val art = BitmapFactory.decodeByteArray(artBytes, 0, artBytes.size, options) ?: return@runCatching null
        val artPixels = IntArray(art.width * art.height).also { art.getPixels(it, 0, art.width, 0, 0, art.width, art.height) }
        val artBounds = BadgeColouring.opaqueBounds(artPixels, art.width, art.height) ?: return@runCatching null
        val cropped = Bitmap.createBitmap(art, artBounds[0], artBounds[1], artBounds[2] - artBounds[0], artBounds[3] - artBounds[1])
        val tw = bounds[2] - bounds[0]
        val th = bounds[3] - bounds[1]
        val scaled = Bitmap.createScaledBitmap(cropped, tw, th, true)
        val small = IntArray(tw * th).also { scaled.getPixels(it, 0, tw, 0, 0, tw, th) }
        val coloured = BadgeColouring.colour(pixels, w, h, small, tw, th)
        Bitmap.createBitmap(coloured, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }.getOrNull()

    private fun table(context: Context): Map<String, BadgeEntry> =
        table ?: context.applicationContext.assets.open(TABLE).bufferedReader(Charsets.UTF_8)
            .use { BadgeNames.parse(it.readText()) }
            .also { table = it }
}

/**
 * The game's own badge image when it is available. Earned badges are drawn in full colour; missing ones as a
 * dark silhouette of the same shape. While loading, offline, missing, or for groups without rows, [fallback]
 * is drawn.
 */
@Composable
internal fun BadgePicture(
    gameCode: String?,
    index: Int,
    earned: Boolean,
    size: Dp,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val online = LocalSpriteRepository.current?.settings?.collectAsState()?.value?.onlineSprites ?: true
    val group = GameGroup.of(gameCode)?.name
    val loaded by produceState<LoadedBadge?>(null, group, index, online) {
        value = null
        if (group != null) value = BadgePictures.load(context, group, index, online)
    }
    val picture = loaded
    if (picture == null) {
        fallback()
        return
    }
    val bitmap = picture.bitmap
    Image(
        bitmap = bitmap,
        contentDescription = picture.name,
        modifier = modifier.size(size),
        contentScale = ContentScale.Fit,
        filterQuality = if (bitmap.width <= PIXEL_SPRITE_SIDE && bitmap.height <= PIXEL_SPRITE_SIDE) {
            FilterQuality.None
        } else {
            FilterQuality.High
        },
        colorFilter = if (earned) null else SILHOUETTE,
    )
}

/** Keeps the shape of a missing badge and fills it with the dim tone of the gems. */
private val SILHOUETTE: ColorFilter = ColorFilter.tint(SaveDexColors.Abyss.copy(alpha = 0.6f), BlendMode.SrcIn)
