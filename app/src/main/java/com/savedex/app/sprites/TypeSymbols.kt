package com.savedex.app.sprites

import android.content.Context
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import com.savedex.app.ui.background.decodePicture
import com.savedex.app.ui.theme.normalizeTypeName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SYMBOL_CACHE_BYTES = 2 * 1024 * 1024
private const val SYMBOL_MAX_SIDE_PX = 128

/**
 * The round type symbols (white glyph on a coloured disc) of the Sword/Shield generation, served by PokeAPI's sprite
 * repository. They are copyrighted artwork, so nothing is bundled: [RemoteFiles] downloads and caches them on demand.
 * The commit is pinned, like the other raw GitHub sources of the app.
 */
object TypeSymbols {
    private const val BASE =
        "https://raw.githubusercontent.com/PokeAPI/sprites/d7b009d97244ac1454f6ef44ed808ad5b9f8edab/sprites/types/generation-viii/sword-shield/small/"

    /** Normalised Spanish type name to PokeAPI's type id. "???" and unknown names have no symbol. */
    private val ids: Map<String, Int> = mapOf(
        "normal" to 1, "lucha" to 2, "volador" to 3, "veneno" to 4, "tierra" to 5, "roca" to 6,
        "bicho" to 7, "fantasma" to 8, "acero" to 9, "fuego" to 10, "agua" to 11, "planta" to 12,
        "electrico" to 13, "psiquico" to 14, "hielo" to 15, "dragon" to 16, "siniestro" to 17, "hada" to 18,
    )

    /** The file for a type as the app names it (accents and case do not matter), or null when there is none. */
    fun url(typeName: String): String? = ids[normalizeTypeName(typeName)]?.let { BASE + "$it.png" }
}

/** Type symbols decoded once and kept in a small LRU; files come through [RemoteFiles]. */
object TypeSymbolPictures {
    private val bitmaps = object : LruCache<String, ImageBitmap>(SYMBOL_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    /** Off the main thread. Null while offline, when the symbol is not cached, or for a type without one. */
    suspend fun load(context: Context, typeName: String, online: Boolean): ImageBitmap? = withContext(Dispatchers.IO) {
        val url = TypeSymbols.url(typeName) ?: return@withContext null
        bitmaps.get(url)?.let { return@withContext it }
        val bytes = RemoteFiles.get(context).bytes(url, online) ?: return@withContext null
        val bitmap = decodePicture(bytes, SYMBOL_MAX_SIDE_PX) ?: return@withContext null
        bitmaps.put(url, bitmap)
        bitmap
    }
}

/**
 * The symbol of a type at [size]. While it loads, while offline or when there is none, [fallback] is drawn (the
 * coloured dot), so the chip never shows anything else in its place.
 */
@Composable
fun TypeSymbol(
    typeName: String,
    size: Dp,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val online = LocalSpriteRepository.current?.settings?.collectAsState()?.value?.onlineSprites ?: true
    val picture by produceState<ImageBitmap?>(null, typeName, online) {
        value = null
        value = TypeSymbolPictures.load(context, typeName, online)
    }
    val bitmap = picture
    if (bitmap == null) {
        fallback()
        return
    }
    Image(
        bitmap = bitmap,
        contentDescription = null,
        modifier = modifier.size(size),
        contentScale = ContentScale.Fit,
        filterQuality = FilterQuality.High,
    )
}
