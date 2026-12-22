package com.savedex.app.ui.screens.advanced

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.savedex.app.AppRoute
import com.savedex.app.AppUiState
import com.savedex.app.AppViewModel
import com.savedex.app.CreatorShortcuts
import com.savedex.app.advanced.AdvancedViewModel
import com.savedex.app.advanced.CreatorState
import com.savedex.app.sprites.BoxIcon
import com.savedex.app.ui.components.GlassTint
import com.savedex.app.ui.components.SdButton
import com.savedex.app.ui.components.SdButtonStyle
import com.savedex.app.ui.components.SdIcon
import com.savedex.app.ui.components.SdIconButton
import com.savedex.app.ui.components.SdIconImage
import com.savedex.app.ui.components.SdLoading
import com.savedex.app.ui.components.SdPanel
import com.savedex.app.ui.components.SdTextField
import com.savedex.app.ui.components.SdToggle
import com.savedex.app.ui.components.SdTopBar
import com.savedex.app.ui.components.glass
import com.savedex.app.ui.components.glassCell
import com.savedex.app.ui.components.keyboardOpen
import com.savedex.app.ui.components.sdClickable
import com.savedex.app.ui.screens.gameCodeOf
import com.savedex.app.ui.screens.LegalityBadge
import com.savedex.app.ui.screens.StatLabels
import com.savedex.app.ui.screens.StatShortLabels
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.core.domain.DraftOptions
import com.savedex.core.domain.NamedId
import com.savedex.core.domain.PokemonDraft
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.Term
import com.savedex.core.domain.shownName
import com.savedex.core.domain.tr
import java.text.Normalizer
import java.util.Locale

private const val MOVE_SLOTS = 4
private const val MAX_NICKNAME = 12
private const val MAX_LEVEL = 100

private sealed interface Field {
    data object Species : Field
    data object Form : Field
    data object Nature : Field
    data object Ability : Field
    data object Item : Field
    data class Move(val index: Int) : Field
}

/** Advanced mode: build a creature from a form, see whether it is legal and put it in the game. */
@Composable
fun AdvancedScreen(state: AppUiState, vm: AppViewModel, modifier: Modifier = Modifier) {
    val route = state.currentRoute as? AppRoute.Create ?: return
    val gameId = route.gameId
    val editSlot = route.editSlot
    if (!state.settings.advancedMode) return

    val advanced: AdvancedViewModel = hiltViewModel()
    val creator by advanced.creator.collectAsState()
    LaunchedEffect(gameId, editSlot) {
        if (editSlot != null) advanced.openEditor(gameId, editSlot) else advanced.openCreator(gameId)
    }
    val dirty = editSlot != null && creator.editSlot == editSlot && creator.dirty
    LaunchedEffect(dirty) { vm.setCreatorDirty(dirty) }
    DisposableEffect(Unit) { onDispose { vm.setCreatorDirty(false) } }

    val formScroll = rememberScrollState()
    var picker by remember { mutableStateOf<Field?>(null) }
    var returnTo by remember { mutableStateOf<Field>(Field.Species) }

    Box(modifier = modifier.fillMaxSize().padding(8.dp)) {
        val options = creator.options
        val open = picker
        if (open != null && options != null) {
            // The form is not composed meanwhile, so d-pad focus cannot wander behind the picker.
            FieldPicker(
                field = open,
                creator = creator,
                options = options,
                onPick = { id ->
                    applyChoice(advanced, open, id)
                    picker = null
                },
                onDismiss = { picker = null },
            )
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SdTopBar(
                    title = if (editSlot != null) tr("Editar Pokémon") else tr("Crear Pokémon"),
                    onBack = { vm.navigateBack() },
                )
                val error = creator.error
                when {
                    creator.gameId != gameId || creator.editSlot != editSlot || creator.loading -> Box(
                        Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        SdLoading(text = tr("Preparando el taller…"))
                    }
                    error != null || options == null -> SdPanel(Modifier.fillMaxWidth()) {
                        Text(
                            text = error ?: tr("No se pudieron cargar las opciones de este juego."),
                            style = MaterialTheme.typography.bodyLarge,
                            color = SaveDexColors.Ink,
                        )
                        SdButton(
                            text = tr("Reintentar"),
                            onClick = {
                                if (editSlot != null) advanced.openEditor(gameId, editSlot) else advanced.openCreator(gameId)
                            },
                            icon = SdIcon.Refresh,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    else -> CreatorForm(
                        state = state,
                        vm = vm,
                        creator = creator,
                        options = options,
                        advanced = advanced,
                        scroll = formScroll,
                        focusField = returnTo,
                        onOpenPicker = { field ->
                            returnTo = field
                            picker = field
                        },
                        onSave = {
                            val preview = creator.preview ?: return@CreatorForm
                            if (editSlot != null) {
                                vm.saveEdited(gameId, editSlot, creator.draft, preview.pokemon.info.shortLabel())
                            } else {
                                vm.putCreated(gameId, preview.pokemon)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                }
            }
        }
    }
}

private fun PokemonInfo.shortLabel(): String = shownName

private fun applyChoice(advanced: AdvancedViewModel, field: Field, id: Int) {
    when (field) {
        Field.Species -> advanced.selectSpecies(id)
        Field.Form -> advanced.edit { it.copy(form = id) }
        Field.Nature -> advanced.edit { it.copy(nature = id) }
        Field.Ability -> advanced.edit { it.copy(ability = id) }
        Field.Item -> advanced.edit { it.copy(heldItem = id) }
        is Field.Move -> advanced.edit { draft ->
            val moves = MutableList(MOVE_SLOTS) { draft.moves.getOrElse(it) { 0 } }
            moves[field.index] = id
            draft.copy(moves = moves.filter { it != 0 })
        }
    }
}

private fun List<NamedId>.nameOf(id: Int, term: Term, fallback: String): String =
    firstOrNull { it.id == id }?.name?.takeIf { it.isNotBlank() }?.let(term::of) ?: fallback

/** The names as shown, for a list that is also searched by them. */
private fun List<NamedId>.shownAs(term: Term): List<NamedId> = map { it.copy(name = term.of(it.name)) }

private val NumberedForm = Regex("Forma (\\d+)")

private fun formLabel(name: String): String = when {
    name.isBlank() || name == "Normal" -> tr("Normal")
    else -> NumberedForm.matchEntire(name)?.let { tr("Forma {0}", it.groupValues[1]) } ?: Term.FORM.of(name)
}

private fun List<NamedId>.withNone(): List<NamedId> =
    if (any { it.id == 0 }) this else listOf(NamedId(0, tr("Ninguno"))) + this

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreatorForm(
    state: AppUiState,
    vm: AppViewModel,
    creator: CreatorState,
    options: DraftOptions,
    advanced: AdvancedViewModel,
    scroll: ScrollState,
    focusField: Field,
    onOpenPicker: (Field) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val returnRequester = remember { FocusRequester() }
    LaunchedEffect(state.dialog == null) {
        if (state.dialog == null) {
            withFrameNanos { }
            runCatching { returnRequester.requestFocus() }
        }
    }

    fun fieldModifier(field: Field): Modifier =
        if (field == focusField) Modifier.focusRequester(returnRequester) else Modifier

    BoxWithConstraints(modifier) {
        val roomy = maxWidth >= 520.dp
        val draft = creator.draft
        val species = draft.species
        val speciesOptions = creator.speciesOptions

        @Composable
        fun Fields() {
            PickField(
                label = tr("Especie"),
                value = if (species > 0) options.species.nameOf(species, Term.SPECIES, tr("Elegir…")) else tr("Elegir…"),
                onClick = { onOpenPicker(Field.Species) },
                modifier = fieldModifier(Field.Species),
            )
            if (species <= 0) return

            val forms = speciesOptions?.forms.orEmpty()
            if (forms.size > 1) {
                PickField(
                    label = tr("Forma"),
                    value = formLabel(forms.getOrNull(draft.form).orEmpty()),
                    onClick = { onOpenPicker(Field.Form) },
                    modifier = fieldModifier(Field.Form),
                )
            }
            SdTextField(
                value = draft.nickname,
                onValueChange = { text -> advanced.edit { it.copy(nickname = text.take(MAX_NICKNAME)) } },
                label = tr("Apodo (opcional)"),
                modifier = Modifier.glassCell(cornerRadius = 20.dp).padding(10.dp),
            )
            NumberStepper(tr("Nivel"), draft.level, 1, MAX_LEVEL, 1) { level -> advanced.edit { it.copy(level = level) } }
            if (options.natures.isNotEmpty()) {
                PickField(
                    label = tr("Naturaleza"),
                    value = options.natures.nameOf(draft.nature, Term.NATURE, tr("Elegir…")),
                    onClick = { onOpenPicker(Field.Nature) },
                    modifier = fieldModifier(Field.Nature),
                )
            }
            val abilities = speciesOptions?.abilities.orEmpty()
            if (abilities.isNotEmpty()) {
                PickField(
                    label = tr("Habilidad"),
                    value = abilities.nameOf(draft.ability, Term.ABILITY, tr("Elegir…")),
                    onClick = { onOpenPicker(Field.Ability) },
                    modifier = fieldModifier(Field.Ability),
                )
            }
            if (options.items.isNotEmpty()) {
                PickField(
                    label = tr("Objeto"),
                    value = if (draft.heldItem == 0) tr("Ninguno") else options.items.nameOf(draft.heldItem, Term.ITEM, tr("Ninguno")),
                    onClick = { onOpenPicker(Field.Item) },
                    modifier = fieldModifier(Field.Item),
                )
            }
            for (index in 0 until MOVE_SLOTS) {
                val move = draft.moves.getOrElse(index) { 0 }
                PickField(
                    label = tr("Movimiento {0}", index + 1),
                    value = if (move == 0) tr("Ninguno") else options.moves.nameOf(move, Term.MOVE, tr("Ninguno")),
                    onClick = { onOpenPicker(Field.Move(index)) },
                    modifier = fieldModifier(Field.Move(index)),
                )
            }
            SdToggle(
                checked = draft.shiny,
                onCheckedChange = { shiny -> advanced.edit { it.copy(shiny = shiny) } },
                label = tr("Variocolor"),
                modifier = Modifier.glassCell(cornerRadius = 20.dp),
            )
            GeneSection(draft, options, advanced)
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (roomy) {
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.38f)
                            .verticalScroll(rememberScrollState())
                            .padding(4.dp),
                    ) {
                        PreviewCard(creator, options, state.gameCodeOf(creator.gameId))
                    }
                    Column(
                        modifier = Modifier
                            .weight(0.62f)
                            .verticalScroll(scroll)
                            .imePadding()
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Fields()
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(scroll)
                        .imePadding()
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PreviewCard(creator, options, state.gameCodeOf(creator.gameId))
                    Fields()
                }
            }

            val canLegalize = species > 0 && !creator.legalizing
            val canSave = creator.preview != null && !creator.checking && !creator.legalizing && !state.creating

            val legalizeNow by rememberUpdatedState { if (canLegalize) advanced.legalize() }
            val saveNow by rememberUpdatedState { if (canSave) onSave() }
            DisposableEffect(vm) {
                val mine = CreatorShortcuts(legalize = { legalizeNow() }, save = { saveNow() })
                vm.creatorShortcuts = mine
                onDispose { if (vm.creatorShortcuts === mine) vm.creatorShortcuts = null }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SdButton(
                    text = tr("Legalizar"),
                    onClick = { advanced.legalize() },
                    style = SdButtonStyle.Secondary,
                    enabled = canLegalize,
                    icon = SdIcon.Check,
                    shortcut = "X",
                )
                SdButton(
                    text = if (creator.editing) tr("Guardar cambios") else tr("Guardar"),
                    onClick = onSave,
                    enabled = canSave,
                    icon = SdIcon.Save,
                    shortcut = "Y",
                )
            }
        }
    }
}

@Composable
private fun PreviewCard(creator: CreatorState, options: DraftOptions, gameCode: String?) {
    val draft = creator.draft
    val preview = creator.preview
    SdPanel(Modifier.fillMaxWidth()) {
        if (draft.species <= 0) {
            Text(
                text = tr("Elige una especie para empezar."),
                style = MaterialTheme.typography.bodyLarge,
                color = SaveDexColors.Ink,
            )
            return@SdPanel
        }
        val info = preview?.pokemon?.info
        // The portrait is the game's own box icon (HOME art where the game has none).
        BoxIcon(
            species = draft.species,
            form = draft.form,
            shiny = draft.shiny,
            female = info?.gender == 1,
            isEgg = false,
            gameCode = gameCode,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(96.dp),
        )
        Text(
            text = draft.nickname.ifBlank { options.species.nameOf(draft.species, Term.SPECIES, "") },
            style = MaterialTheme.typography.titleLarge,
            color = SaveDexColors.Ink,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = tr("Nv. {0}", draft.level),
            style = MaterialTheme.typography.bodyMedium,
            color = SaveDexColors.Ink,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        )
        creator.notice?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = SaveDexColors.Ink,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .glassCell(cornerRadius = 14.dp)
                    .padding(10.dp),
            )
        }
        when {
            creator.legalizing -> SdLoading(Modifier.align(Alignment.CenterHorizontally), text = tr("Legalizando…"))
            creator.checking -> SdLoading(Modifier.align(Alignment.CenterHorizontally), text = tr("Comprobando…"))
            preview != null -> LegalityBadge(preview.report)
        }
    }
}

@Composable
private fun GeneSection(draft: PokemonDraft, options: DraftOptions, advanced: AdvancedViewModel) {
    SectionLabel(tr("Valores individuales (IV, máx. {0})", options.maxIv))
    StatShortLabels.forEachIndexed { index, label ->
        NumberStepper(label, draft.ivs.getOrElse(index) { 0 }, 0, options.maxIv, 1, StatLabels[index]) { value ->
            advanced.edit { current ->
                current.copy(ivs = current.ivs.toMutableList().also { it[index] = value })
            }
        }
    }

    SectionLabel(tr("Puntos de esfuerzo (EV): {0} de {1}", draft.evs.sum(), options.maxEvTotal))
    val step = when {
        options.maxEv > 255 -> 1024
        options.maxEv >= 252 -> 4
        else -> 1
    }
    StatShortLabels.forEachIndexed { index, label ->
        NumberStepper(label, draft.evs.getOrElse(index) { 0 }, 0, options.maxEv, step, StatLabels[index]) { value ->
            advanced.edit { current ->
                // Never let the six values pass the game's total.
                val others = current.evs.sum() - current.evs.getOrElse(index) { 0 }
                val allowed = value.coerceAtMost((options.maxEvTotal - others).coerceAtLeast(0))
                current.copy(evs = current.evs.toMutableList().also { it[index] = allowed })
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = SaveDexColors.Ink,
        modifier = Modifier
            .glass(cornerRadius = 20.dp, tint = GlassTint.Regular)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun PickField(label: String, value: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .sdClickable(onClick = onClick)
            .glassCell(cornerRadius = 20.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = SaveDexColors.Ink,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = SaveDexColors.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        SdIconImage(SdIcon.Right, Modifier.size(18.dp), tint = SaveDexColors.Ink)
    }
}

/**
 * One number. With the d-pad, left and right change it and A jumps between the limits; with a finger,
 * the − and + ends step it and the bar can be tapped or dragged.
 */
@Composable
private fun NumberStepper(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    step: Int,
    description: String? = null,
    onChange: (Int) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onChange)
    val shape = RoundedCornerShape(20.dp)

    fun set(next: Int) {
        val clamped = next.coerceIn(min, max)
        if (clamped != currentValue) currentOnChange(clamped)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                val isConfirm = event.key == Key.DirectionCenter || event.key == Key.Enter
                when {
                    event.key == Key.DirectionLeft -> {
                        if (event.type == KeyEventType.KeyDown) set(currentValue - step)
                        true
                    }
                    event.key == Key.DirectionRight -> {
                        if (event.type == KeyEventType.KeyDown) set(currentValue + step)
                        true
                    }
                    isConfirm -> {
                        if (event.type == KeyEventType.KeyUp) set(if (currentValue >= max) min else max)
                        true
                    }
                    else -> false
                }
            }
            .focusable()
            .semantics { contentDescription = tr("{0}: {1}, de {2} a {3}", description ?: label, value, min, max) }
            .glassCell(cornerRadius = 20.dp, selected = focused)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = SaveDexColors.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(52.dp),
        )
        StepEnd("-") { set(currentValue - step) }
        Box(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .pointerInput(min, max) {
                    detectTapGestures { offset ->
                        set(min + ((max - min) * (offset.x / size.width).coerceIn(0f, 1f) + 0.5f).toInt())
                    }
                }
                .pointerInput(min, max) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        set(min + ((max - min) * (change.position.x / size.width).coerceIn(0f, 1f) + 0.5f).toInt())
                    }
                }
                .drawBehind {
                    val track = 10.dp.toPx()
                    val top = (size.height - track) / 2f
                    val fraction = if (max > min) (value - min).toFloat() / (max - min) else 0f
                    val corner = CornerRadius(track / 2f)
                    drawRoundRect(SaveDexColors.Ink.copy(alpha = 0.2f), Offset(0f, top), Size(size.width, track), corner)
                    drawRoundRect(
                        SaveDexColors.Primary,
                        Offset(0f, top),
                        Size(size.width * fraction.coerceIn(0f, 1f), track),
                        corner,
                    )
                },
        )
        StepEnd("+") { set(currentValue + step) }
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = SaveDexColors.Ink,
            textAlign = TextAlign.End,
            modifier = Modifier.width(48.dp),
        )
    }
}

/** Touch-only: the d-pad uses left and right on the whole row. */
@Composable
private fun StepEnd(symbol: String, onStep: () -> Unit) {
    val currentOnStep by rememberUpdatedState(onStep)
    Box(
        modifier = Modifier
            .size(width = 44.dp, height = 48.dp)
            .glassCell(cornerRadius = 14.dp)
            .pointerInput(Unit) { detectTapGestures { currentOnStep() } },
        contentAlignment = Alignment.Center,
    ) {
        Text(text = symbol, style = MaterialTheme.typography.titleLarge, color = SaveDexColors.Ink)
    }
}

private val Marks = Regex("\\p{InCombiningDiacriticalMarks}+")

private fun searchKey(text: String): String =
    Marks.replace(Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD), "")

/** In-tree overlay with a searchable list, safe on the second display. */
@Composable
private fun FieldPicker(
    field: Field,
    creator: CreatorState,
    options: DraftOptions,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val draft = creator.draft
    val title: String
    val choices: List<NamedId>
    val selected: Int
    when (field) {
        Field.Species -> {
            title = tr("Especie")
            choices = remember(options) { options.species.shownAs(Term.SPECIES) }
            selected = draft.species
        }
        Field.Form -> {
            title = tr("Forma")
            choices = creator.speciesOptions?.forms.orEmpty()
                .mapIndexed { index, name -> NamedId(index, formLabel(name)) }
            selected = draft.form
        }
        Field.Nature -> {
            title = tr("Naturaleza")
            choices = remember(options) { options.natures.shownAs(Term.NATURE) }
            selected = draft.nature
        }
        Field.Ability -> {
            title = tr("Habilidad")
            choices = creator.speciesOptions?.abilities.orEmpty().shownAs(Term.ABILITY)
            selected = draft.ability
        }
        Field.Item -> {
            title = tr("Objeto")
            choices = remember(options) { options.items.shownAs(Term.ITEM).withNone() }
            selected = draft.heldItem
        }
        is Field.Move -> {
            title = tr("Movimiento {0}", field.index + 1)
            choices = remember(options) { options.moves.shownAs(Term.MOVE).withNone() }
            selected = draft.moves.getOrElse(field.index) { 0 }
        }
    }

    var query by remember { mutableStateOf("") }
    val searchable = choices.size > 8
    val typing = searchable && keyboardOpen()
    val keys = remember(choices) { choices.map { searchKey(it.name) } }
    val shown = remember(choices, query) {
        val wanted = searchKey(query.trim())
        if (wanted.isEmpty()) choices else choices.filterIndexed { index, _ -> wanted in keys[index] }
    }
    val startIndex = remember { choices.indexOfFirst { it.id == selected }.coerceAtLeast(0) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = startIndex)
    val startRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { startRequester.requestFocus() }
    }

    if (LocalOnBackPressedDispatcherOwner.current != null) {
        BackHandler(onBack = onDismiss)
    }

    SdPanel(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .onPreviewKeyEvent { event ->
                val isBack = event.key == Key.Back || event.key == Key.Escape || event.key == Key.ButtonB
                if (isBack && event.type == KeyEventType.KeyUp) onDismiss()
                isBack
            },
    ) {
        if (!typing) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = SaveDexColors.Ink,
                    modifier = Modifier.weight(1f),
                )
                SdIconButton(SdIcon.Close, tr("Cerrar"), onDismiss)
            }
        }
        if (searchable) {
            SdTextField(value = query, onValueChange = { query = it }, label = if (typing) tr("Buscar: {0}", title) else tr("Buscar"))
        }
        if (shown.isEmpty()) {
            Text(
                text = tr("No hay resultados."),
                style = MaterialTheme.typography.bodyLarge,
                color = SaveDexColors.Ink,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = 4.dp),
            // Room for the focus ring, which the list would clip.
            contentPadding = PaddingValues(5.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(shown) { index, choice ->
                val chosen = choice.id == selected
                val takesFocus = query.isEmpty() && index == startIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (takesFocus) Modifier.focusRequester(startRequester) else Modifier)
                        .sdClickable { onPick(choice.id) }
                        .glassCell(cornerRadius = 18.dp, selected = chosen)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (chosen) SdIconImage(SdIcon.Check, Modifier.size(18.dp), tint = SaveDexColors.Ink)
                    Text(
                        text = choice.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = SaveDexColors.Ink,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
