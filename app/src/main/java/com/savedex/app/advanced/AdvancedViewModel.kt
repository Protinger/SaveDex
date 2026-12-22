package com.savedex.app.advanced

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.savedex.core.domain.AdvancedTools
import com.savedex.core.domain.DraftOptions
import com.savedex.core.domain.DraftResult
import com.savedex.core.domain.LegalityReport
import com.savedex.core.domain.LegalityVerdict
import com.savedex.core.domain.PokemonDraft
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.SlotRef
import com.savedex.core.domain.SpeciesOptions
import com.savedex.core.domain.Texts
import com.savedex.core.domain.tr
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** The last on-demand legality check; [key] says which creature it belongs to. */
data class LegalityCheck(
    val key: String? = null,
    val busy: Boolean = false,
    val report: LegalityReport? = null,
    val failed: Boolean = false,
)

/** The creation form. A draft with species 0 has nothing chosen yet. */
data class CreatorState(
    val gameId: String? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val options: DraftOptions? = null,
    val speciesOptions: SpeciesOptions? = null,
    val draft: PokemonDraft = PokemonDraft(species = 0),
    /** What would be written right now; null while it is out of date. */
    val preview: DraftResult? = null,
    val checking: Boolean = false,
    val legalizing: Boolean = false,
    val notice: String? = null,
    /** Set while editing the creature in this slot instead of creating a new one. */
    val editSlot: SlotRef? = null,
    /** The draft as read from the save; null when creating. */
    val original: PokemonDraft? = null,
) {
    val editing: Boolean get() = editSlot != null

    /** Editing and the form differs from what the save holds. */
    val dirty: Boolean get() = original != null && draft != original
}

/** Advanced mode only. Nothing is read, and the bridge is not touched, until a screen asks. */
@HiltViewModel
class AdvancedViewModel @Inject constructor(
    private val tools: AdvancedTools,
    private val realSaveAccess: RealSaveAccess,
    private val repository: SaveRepository,
) : ViewModel() {

    private val _boxLegality = MutableStateFlow<Map<SlotRef, LegalityVerdict>>(emptyMap())

    /** Verdicts of the party and the tracked box of the current game; empty when not tracking. See [trackBoxLegality]. */
    val boxLegality: StateFlow<Map<SlotRef, LegalityVerdict>> = _boxLegality.asStateFlow()

    private val _autoCheck = MutableStateFlow(LegalityCheck())

    /** Result of the automatic check of the selected creature; match [LegalityCheck.key] with [legalityKey]. */
    val autoCheck: StateFlow<LegalityCheck> = _autoCheck.asStateFlow()

    private var cacheOwner: String? = null
    private var cacheLanguage: String? = null
    private val verdictCache = mutableMapOf<Int, Map<Int, LegalityVerdict>>()
    private val reportCache = mutableMapOf<String, LegalityReport>()
    private var cachedSave: Pair<String, ByteArray>? = null
    private var boxJob: Job? = null
    private var autoJob: Job? = null

    private val _creator = MutableStateFlow(CreatorState())
    val creator: StateFlow<CreatorState> = _creator.asStateFlow()

    private val _check = MutableStateFlow(LegalityCheck())
    val check: StateFlow<LegalityCheck> = _check.asStateFlow()

    private var save: ByteArray? = null
    private var loadJob: Job? = null
    private var speciesJob: Job? = null
    private var previewJob: Job? = null
    private var checkJob: Job? = null

    /**
     * Keeps [boxLegality] current for the party and [box] ([SlotRef.PARTY] is always included). Call it whenever
     * the game, its [revision] (a number that changes with every fresh read of the save), the visible box or
     * advanced mode change. Previous work is cancelled, results are cached per revision and box, and
     * nothing runs unless [enabled] and [gameId] are set.
     */
    fun trackBoxLegality(gameId: String?, box: Int?, revision: Long, enabled: Boolean) {
        boxJob?.cancel()
        if (!enabled || gameId == null || box == null) {
            _boxLegality.value = emptyMap()
            return
        }
        val owner = "$gameId|$revision"
        claimCache(owner)
        val wanted = listOf(SlotRef.PARTY, box).distinct()
        _boxLegality.value = flatten(wanted)
        if (wanted.all { it in verdictCache }) return
        boxJob = viewModelScope.launch {
            val bytes = saveFor(gameId, revision) ?: return@launch
            for (index in wanted) {
                if (index in verdictCache) continue
                val result = safely { tools.checkBox(bytes, index) } ?: continue
                if (cacheOwner != owner) return@launch
                verdictCache[index] = result
                _boxLegality.value = flatten(wanted)
            }
        }
    }

    /**
     * Checks the selected creature without a button: debounced by [AUTO_CHECK_DELAY_MILLIS], the previous check is
     * cancelled and finished reports are cached. Pass a null [slot] (or [enabled] false) to clear it. The result
     * is in [autoCheck] under the key [legalityKey]. Bank creatures cannot be checked: the tools need a save slot.
     */
    fun trackSelectedLegality(gameId: String?, slot: SlotRef?, revision: Long, enabled: Boolean) {
        autoJob?.cancel()
        if (!enabled || gameId == null || slot == null) {
            _autoCheck.value = LegalityCheck()
            return
        }
        val key = legalityKey(gameId, slot, revision)
        claimCache("$gameId|$revision")
        val cached = reportCache[key]
        if (cached != null) {
            _autoCheck.value = LegalityCheck(key = key, report = cached)
            return
        }
        _autoCheck.value = LegalityCheck(key = key, busy = true)
        autoJob = viewModelScope.launch {
            delay(AUTO_CHECK_DELAY_MILLIS)
            val report = safely { saveFor(gameId, revision)?.let { tools.check(it, slot) } }
            if (report != null) reportCache[key] = report
            _autoCheck.value = LegalityCheck(key = key, report = report, failed = report == null)
        }
    }

    fun legalityKey(gameId: String, slot: SlotRef, revision: Long): String =
        "$gameId|${slot.box}|${slot.slot}|$revision"

    private fun claimCache(owner: String) {
        if (cacheOwner == owner && cacheLanguage == Texts.language) return
        cacheOwner = owner
        // The reports are written in the language of the moment.
        cacheLanguage = Texts.language
        verdictCache.clear()
        reportCache.clear()
        cachedSave = null
    }

    private fun flatten(boxes: List<Int>): Map<SlotRef, LegalityVerdict> = buildMap {
        for (index in boxes) {
            verdictCache[index]?.forEach { (slot, verdict) -> put(SlotRef(index, slot), verdict) }
        }
    }

    private suspend fun saveFor(gameId: String, revision: Long): ByteArray? {
        val key = "$gameId|$revision"
        cachedSave?.takeIf { it.first == key }?.let { return it.second }
        val bytes = safely { readSave(gameId) } ?: return null
        if (cacheOwner == key) cachedSave = key to bytes
        return bytes
    }

    fun checkLegality(gameId: String, slot: SlotRef, key: String) {
        checkJob?.cancel()
        _check.value = LegalityCheck(key = key, busy = true)
        checkJob = viewModelScope.launch {
            val report = safely { readSave(gameId)?.let { tools.check(it, slot) } }
            _check.value = LegalityCheck(key = key, report = report, failed = report == null)
        }
    }

    /** Re-reads the save every time; the draft survives when the game is the same. */
    fun openCreator(gameId: String) {
        loadJob?.cancel()
        speciesJob?.cancel()
        previewJob?.cancel()
        save = null
        _creator.update { state ->
            if (state.gameId == gameId && !state.editing) {
                state.copy(loading = true, error = null, preview = null, checking = false, legalizing = false, notice = null)
            } else {
                CreatorState(gameId = gameId, loading = true)
            }
        }
        loadJob = viewModelScope.launch {
            val bytes = safely { readSave(gameId) }
            val options = bytes?.let { safely { tools.options(it) } }
            if (bytes == null || options == null) {
                _creator.update {
                    it.copy(
                        loading = false,
                        options = null,
                        error = if (bytes == null) {
                            tr("No se pudo leer la partida. Comprueba que el archivo sigue en su sitio.")
                        } else {
                            tr("Este juego todavía no permite crear Pokémon.")
                        },
                    )
                }
                return@launch
            }
            save = bytes
            _creator.update {
                val draft = it.draft.copy(
                    ivs = it.draft.ivs.map { value -> value.coerceIn(0, options.maxIv) },
                    evs = it.draft.evs.map { value -> value.coerceIn(0, options.maxEv) },
                )
                it.copy(loading = false, options = options, draft = draft)
            }
            val species = _creator.value.draft.species
            if (species > 0) {
                val speciesOptions = safely { tools.speciesOptions(bytes, species) }
                _creator.update { it.copy(speciesOptions = speciesOptions) }
                schedulePreview()
            }
        }
    }

    /** Opens the creator on the creature in [slot]; always re-reads the save. */
    fun openEditor(gameId: String, slot: SlotRef) {
        loadJob?.cancel()
        speciesJob?.cancel()
        previewJob?.cancel()
        save = null
        _creator.value = CreatorState(gameId = gameId, loading = true, editSlot = slot)
        loadJob = viewModelScope.launch {
            val bytes = safely { readSave(gameId) }
            val options = bytes?.let { safely { tools.options(it) } }
            val draft = bytes?.let { safely { tools.draftOf(it, slot) } }
            if (bytes == null || options == null || draft == null) {
                _creator.update {
                    it.copy(
                        loading = false,
                        options = null,
                        error = if (bytes == null) {
                            tr("No se pudo leer la partida. Comprueba que el archivo sigue en su sitio.")
                        } else {
                            tr("No se puede editar este Pokémon.")
                        },
                    )
                }
                return@launch
            }
            save = bytes
            val speciesOptions = safely { tools.speciesOptions(bytes, draft.species) }
            _creator.update {
                it.copy(
                    loading = false,
                    options = options,
                    speciesOptions = speciesOptions,
                    draft = draft,
                    original = draft,
                )
            }
            schedulePreview()
        }
    }

    fun selectSpecies(species: Int) {
        val bytes = save ?: return
        if (_creator.value.draft.species == species) return
        speciesJob?.cancel()
        previewJob?.cancel()
        _creator.update {
            it.copy(
                draft = it.draft.copy(species = species, form = 0, ability = 0, nickname = "", moves = emptyList()),
                speciesOptions = null,
                preview = null,
                checking = true,
                legalizing = false,
                notice = null,
            )
        }
        speciesJob = viewModelScope.launch {
            val speciesOptions = safely { tools.speciesOptions(bytes, species) }
            _creator.update {
                it.copy(
                    speciesOptions = speciesOptions,
                    draft = it.draft.copy(ability = speciesOptions?.abilities?.firstOrNull()?.id ?: 0),
                )
            }
            schedulePreview()
        }
    }

    fun edit(change: (PokemonDraft) -> PokemonDraft) {
        _creator.update { it.copy(draft = change(it.draft), preview = null, legalizing = false, notice = null) }
        schedulePreview()
    }

    fun legalize() {
        val bytes = save ?: return
        val draft = _creator.value.draft
        if (draft.species <= 0) return
        previewJob?.cancel()
        _creator.update { it.copy(legalizing = true, checking = false, preview = null, notice = null) }
        previewJob = viewModelScope.launch {
            val legal = safely { tools.legalize(bytes, draft) }
            if (legal != null) {
                _creator.update {
                    it.copy(
                        draft = it.mirroring(legal.pokemon.info),
                        preview = legal,
                        legalizing = false,
                        notice = tr("Ajustado para que sea legal. Revisa los cambios antes de guardar."),
                    )
                }
            } else {
                val asDrafted = safely { buildDraft(bytes, draft) }
                _creator.update {
                    it.copy(
                        preview = asDrafted,
                        legalizing = false,
                        notice = tr("No hay ninguna forma legal de conseguir este Pokémon en este juego."),
                    )
                }
            }
        }
    }

    /** Rebuilds the creature once the user stops changing things. */
    private fun schedulePreview() {
        previewJob?.cancel()
        val bytes = save ?: return
        if (_creator.value.draft.species <= 0) return
        _creator.update { it.copy(checking = true) }
        previewJob = viewModelScope.launch {
            delay(PREVIEW_DELAY_MILLIS)
            val draft = _creator.value.draft
            val result = safely { buildDraft(bytes, draft) }
            _creator.update {
                it.copy(
                    preview = result,
                    checking = false,
                    notice = if (result == null) tr("Esa combinación no se puede crear en este juego.") else it.notice,
                )
            }
        }
    }

    /** When editing, only what differs from the stored creature changes; otherwise it is built from scratch. */
    private suspend fun buildDraft(bytes: ByteArray, draft: PokemonDraft): DraftResult? {
        val slot = _creator.value.editSlot
        return if (slot != null) tools.modify(bytes, slot, draft) else tools.build(bytes, draft)
    }

    private fun CreatorState.mirroring(info: PokemonInfo): PokemonDraft {
        val known = options ?: return draft
        return draft.copy(
            form = info.form,
            nickname = if (info.nickname.equals(info.speciesName, ignoreCase = true)) "" else info.nickname,
            level = info.level,
            shiny = info.shiny,
            ivs = info.ivs,
            evs = info.evs,
            nature = known.natures.firstOrNull { it.name == info.nature }?.id ?: draft.nature,
            ability = speciesOptions?.abilities?.firstOrNull { it.name == info.ability }?.id ?: draft.ability,
            heldItem = if (info.heldItem.isBlank()) 0 else {
                known.items.firstOrNull { it.name == info.heldItem }?.id ?: draft.heldItem
            },
            moves = info.moves.mapNotNull { name -> known.moves.firstOrNull { it.name == name }?.id }.filter { it != 0 },
        )
    }

    private suspend fun readSave(gameId: String): ByteArray? = withContext(Dispatchers.IO) {
        val game = repository.getGame(gameId) ?: return@withContext null
        realSaveAccess.read(game.realPath)
    }

    private suspend fun <T> safely(block: suspend () -> T?): T? = try {
        withContext(Dispatchers.Default) { block() }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private companion object {
        const val PREVIEW_DELAY_MILLIS = 400L
        const val AUTO_CHECK_DELAY_MILLIS = 150L
    }
}
