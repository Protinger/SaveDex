package com.savedex.app.sprites

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * What a per-game picture shows. [Loading] draws nothing at all, so the HOME picture can never flash before the
 * game's own one; [Fallback] is reached only once the per-game source has definitively failed.
 */
internal enum class PicturePhase { Loading, Ready, Fallback }

/** First frame: a cached picture is drawn at once, a known miss goes straight to HOME, anything else waits. */
internal fun initialPhase(cached: Boolean, knownAbsent: Boolean): PicturePhase = when {
    cached -> PicturePhase.Ready
    knownAbsent -> PicturePhase.Fallback
    else -> PicturePhase.Loading
}

/** After the disk/network attempt: the picture, or (missing form, offline with nothing cached, error) HOME. */
internal fun phaseAfterLoad(loaded: Boolean): PicturePhase = if (loaded) PicturePhase.Ready else PicturePhase.Fallback

/** Result of walking a list of candidate files. */
internal sealed interface Pick<out T> {
    class Found<T>(val value: T) : Pick<T>

    /** Every candidate answered "does not exist" (or could not be decoded): definitive, worth remembering. */
    data object Missing : Pick<Nothing>

    /** Offline or a network error hid at least one candidate: not definitive, try again later. */
    data object Unavailable : Pick<Nothing>
}

/**
 * First candidate that exists and decodes. With [stopOnTrouble] a network problem ends the search at once (a later
 * candidate would be a worse picture than the one that failed); otherwise the walk goes on and only reports
 * [Pick.Unavailable] when nothing was found.
 */
internal suspend fun <T : Any> firstAvailable(
    urls: List<String>,
    stopOnTrouble: Boolean,
    fetch: suspend (String) -> RemoteFiles.Result,
    decode: suspend (String, ByteArray) -> T?,
): Pick<T> {
    var trouble = false
    for (url in urls) {
        when (val result = fetch(url)) {
            is RemoteFiles.Result.Loaded -> decode(url, result.bytes)?.let { return Pick.Found(it) }
            RemoteFiles.Result.Missing -> Unit
            RemoteFiles.Result.Unavailable -> {
                if (stopOnTrouble) return Pick.Unavailable
                trouble = true
            }
        }
    }
    return if (trouble) Pick.Unavailable else Pick.Missing
}

/** The "online sprites" setting; only a change of that one flag recomposes the caller, not any other setting. */
@Composable
internal fun rememberOnlineSprites(): State<Boolean> {
    val repository = LocalSpriteRepository.current
    val flow = remember(repository) {
        repository?.settings?.map { it.onlineSprites }?.distinctUntilChanged()
    }
    val initial = repository?.settings?.value?.onlineSprites ?: true
    return if (flow == null) remember { androidx.compose.runtime.mutableStateOf(true) } else flow.collectAsState(initial)
}
