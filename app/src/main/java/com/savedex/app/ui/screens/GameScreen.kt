package com.savedex.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.savedex.app.AppRoute
import com.savedex.app.AppUiState
import com.savedex.app.AppViewModel
import com.savedex.app.GameTab
import com.savedex.app.SelectedPokemon
import com.savedex.app.advanced.AdvancedLegalityEffects
import com.savedex.app.advanced.AdvancedViewModel
import com.savedex.app.ui.background.PlaceBackdrop
import com.savedex.app.sprites.PrefetchBattleSprites
import com.savedex.app.sprites.PrefetchBoxIcons
import com.savedex.app.ui.components.FitText
import com.savedex.app.ui.components.GlassCapsule
import com.savedex.app.ui.components.GlassDefaults
import com.savedex.app.ui.components.GlassRoot
import com.savedex.app.ui.components.GlassTint
import com.savedex.app.ui.components.SdButton
import com.savedex.app.ui.components.SdButtonStyle
import com.savedex.app.ui.components.SdIcon
import com.savedex.app.ui.components.SdIconButton
import com.savedex.app.ui.components.SdIconImage
import com.savedex.app.ui.components.SdLoading
import com.savedex.app.ui.components.SdPanel
import com.savedex.app.ui.components.SdTabs
import com.savedex.app.ui.components.SdTopBar
import com.savedex.app.ui.components.TypeChip
import com.savedex.app.ui.components.glass
import com.savedex.app.ui.components.glassCell
import com.savedex.app.ui.components.glassFrame
import com.savedex.app.ui.components.sdClickable
import com.savedex.app.ui.components.titleStyles
import com.savedex.app.ui.components.usingGamepad
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.app.tutorial.TutorialTarget
import com.savedex.app.tutorial.tutorialTarget
import com.savedex.core.domain.LegalityVerdict
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SlotRef
import com.savedex.core.domain.Term
import com.savedex.core.domain.boxLabel
import com.savedex.core.domain.tr

/** Wide enough for three labels, "Partidas" included, in this font. */
private val TabsWidth = 340.dp

/** Width from which tabs share the top bar and actions get a row of their own. */
private val RoomyWidth = 520.dp

/** Height under which the title gives way to the tabs. */
private val LowHeight = 440.dp

/** Back, play and create in the top bar, with the gaps between them. */
private val BarButtonsWidth = 212.dp

/** Width from which the box header and the actions share one row. */
private val InlineActionsWidth = 780.dp
private val BoxActionsWidth = 460.dp

private const val PARTY_SIZE = 6

/** Tall enough for two stacked type chips; three rows still fit the controls screen. */
private val PartyCardHeight = 98.dp

/** Width of the single-screen window, where the header also shows where the game was saved. */
private val SceneHeaderWidth = 780.dp

@Composable
fun GameScreen(state: AppUiState, vm: AppViewModel, dual: Boolean, modifier: Modifier = Modifier) {
    val screen = state.gameScreen
    val game = state.games.firstOrNull { it.id == screen.gameId }
    if (game == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            SdLoading(text = tr("Abriendo la partida…"))
        }
        return
    }

    val advanced: AdvancedViewModel = hiltViewModel()
    AdvancedLegalityEffects(state, advanced)
    val verdicts by advanced.boxLegality.collectAsState()

    Box(modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(8.dp)) {
            val roomy = maxWidth >= RoomyWidth
            val inline = maxWidth >= InlineActionsWidth
            val boxActionsInline = maxWidth >= BoxActionsWidth
            val sceneHeader = maxWidth >= SceneHeaderWidth
            // A phone on its side has little height: the tabs take the title's place so the grid gets another row's worth.
            val low = !dual && !roomy && maxHeight < LowHeight
            val tabsInBar = roomy || low
            val tabsWidth = if (roomy) TabsWidth else maxWidth - BarButtonsWidth
            val tabs = GameTab.entries
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val place = screen.contents?.place
                val create: @Composable () -> Unit = {
                    SdIconButton(
                        icon = SdIcon.Play,
                        contentDescription = tr("Jugar"),
                        onClick = { vm.openPlayPicker(game.id) },
                        modifier = Modifier.tutorialTarget(TutorialTarget.Play),
                    )
                    if (state.settings.advancedMode) {
                        SdIconButton(
                            icon = SdIcon.Add,
                            contentDescription = tr("Crear Pokémon"),
                            onClick = { vm.openCreate(game.id) },
                            modifier = Modifier.tutorialTarget(TutorialTarget.Create),
                        )
                    }
                }
                if (sceneHeader && place != null) {
                    SceneHeader(
                        title = game.title,
                        gameCode = screen.contents.gameCode,
                        place = place,
                        onBack = { vm.navigateBack() },
                    ) {
                        SdTabs(
                            options = tabs.map { it.label },
                            selected = screen.tab.ordinal,
                            onSelect = { vm.selectGameTab(tabs[it]) },
                            modifier = Modifier.width(TabsWidth).tutorialTarget(TutorialTarget.Tabs),
                        )
                        create()
                    }
                } else {
                    // The controls screen gives the width to the tabs: the title is on the other display.
                    SdTopBar(title = if (inline || (!dual && !low)) game.title else "", onBack = { vm.navigateBack() }) {
                        if (tabsInBar) {
                            SdTabs(
                                options = tabs.map { it.label },
                                selected = screen.tab.ordinal,
                                onSelect = { vm.selectGameTab(tabs[it]) },
                                modifier = Modifier.width(tabsWidth).tutorialTarget(TutorialTarget.Tabs),
                            )
                        }
                        create()
                    }
                }
                if (!tabsInBar) {
                    SdTabs(
                        options = tabs.map { it.label },
                        selected = screen.tab.ordinal,
                        onSelect = { vm.selectGameTab(tabs[it]) },
                        modifier = Modifier.tutorialTarget(TutorialTarget.Tabs),
                    )
                }

                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    val contents = screen.contents
                    val loadError = screen.loadError
                    val advancedOn = state.settings.advancedMode
                    when {
                        screen.tab == GameTab.SLOTS -> SlotsPane(state, vm, Modifier.fillMaxSize())
                        loadError != null -> LoadErrorPanel(loadError, vm, Modifier.align(Alignment.Center))
                        contents == null -> SdLoading(
                            modifier = Modifier.align(Alignment.Center),
                            text = tr("Leyendo la partida…"),
                        )
                        screen.tab == GameTab.BOXES -> BoxesTab(
                            state, vm, game.id, contents, boxActionsInline,
                            verdicts = if (advancedOn) verdicts else emptyMap(),
                        )
                        else -> PartyTab(
                            state, vm, game.id, contents, roomy, boxActionsInline,
                            verdicts = if (advancedOn) verdicts else emptyMap(),
                        )
                    }
                }
            }
        }
        // Outside the padding, so its scrim reaches the edges of the screen.
        TransferCelebrationHost(state, active = state.currentRoute is AppRoute.GameDetail)
    }
}

/** The top bar as a small scene of the place where the game was saved, with the usual controls on glass. */
@Composable
private fun SceneHeader(
    title: String,
    gameCode: String?,
    place: com.savedex.core.domain.SavePlace,
    onBack: () -> Unit,
    actions: @Composable () -> Unit,
) {
    GlassRoot(
        background = { PlaceBackdrop(gameCode, place, animate = false) },
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .glassFrame(32.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SdIconButton(icon = SdIcon.Back, contentDescription = tr("Volver"), onClick = onBack)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .glass(cornerRadius = GlassCapsule, tint = GlassTint.Regular)
                    .padding(horizontal = 10.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                FitText(title, titleStyles(), SaveDexColors.Ink)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SdIconImage(SdIcon.Pin, Modifier.size(14.dp), tint = SaveDexColors.Ink)
                    Text(
                        text = Term.PLACE.of(place.name),
                        style = MaterialTheme.typography.labelMedium,
                        color = SaveDexColors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            actions()
        }
    }
}

@Composable
private fun LoadErrorPanel(message: String, vm: AppViewModel, modifier: Modifier = Modifier) {
    SdPanel(modifier = modifier.fillMaxWidth(0.9f)) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = tr("No se pudo leer la partida"),
                style = MaterialTheme.typography.titleLarge,
                color = SaveDexColors.Ink,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = SaveDexColors.Ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            SdButton(tr("Reintentar"), { vm.reloadCurrentGame() }, icon = SdIcon.Refresh)
            SdButton(
                tr("Ver copias guardadas"),
                { vm.selectGameTab(GameTab.SLOTS) },
                style = SdButtonStyle.Secondary,
                icon = SdIcon.History,
            )
        }
    }
}

@Composable
private fun BoxesTab(
    state: AppUiState,
    vm: AppViewModel,
    gameId: String,
    contents: SaveContents,
    wide: Boolean,
    verdicts: Map<SlotRef, LegalityVerdict>,
) {
    val screen = state.gameScreen
    val box = contents.boxes.getOrNull(screen.boxIndex)
    if (box == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            SdPanel {
                Text(
                    text = tr("Esta partida no tiene cajas de almacenamiento."),
                    style = MaterialTheme.typography.bodyLarge,
                    color = SaveDexColors.Ink,
                )
            }
        }
        return
    }
    val held = screen.heldInfo
    // The shown box and its neighbours are decoded in the background, and the focused creature's battle picture
    // (with the party's) is the likely next thing to be asked for.
    val nearBoxes = remember(contents, box.index) {
        (box.index - 1..box.index + 1).mapNotNull { contents.boxes.getOrNull(it)?.slots }
    }
    PrefetchBoxIcons(contents.gameCode, nearBoxes + listOf(contents.party))
    val focusedCreature = box.slots.getOrNull(screen.focusedBoxSlot)
    val likelyNext = remember(contents, focusedCreature) { listOfNotNull(focusedCreature) + contents.party }
    PrefetchBattleSprites(contents.gameCode, likelyNext)
    val selected = state.selectedPokemon?.takeIf {
        it.sourceGameId == gameId && it.slotRef != null && it.slotRef.box != SlotRef.PARTY
    }
    val boxVerdicts = remember(verdicts, box.index) {
        verdicts.entries.filter { it.key.box == box.index }.associate { it.key.slot to it.value }
    }

    @Composable
    fun Header(headerModifier: Modifier) {
        Row(
            modifier = headerModifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SdIconButton(SdIcon.Left, tr("Caja anterior (L)"), { vm.changeGameBox(-1) })
            val title = boxLabel(box.name, box.index)
            val subtitle = if (held != null) {
                tr("Moviendo a {0}", held.displayName())
            } else {
                "${screen.boxIndex + 1}/${contents.boxes.size} · ${box.slots.count { it != null }}/${box.slots.size}"
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .sdClickable { vm.openRenameBoxDialog() }
                    .glass(cornerRadius = GlassCapsule, tint = GlassTint.Regular)
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = SaveDexColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SaveDexColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            SdIconButton(SdIcon.Right, tr("Caja siguiente (R)"), { vm.changeGameBox(1) })
        }
    }

    val actions: @Composable () -> Unit = {
        CreatureActions(
            vm = vm,
            gameId = gameId,
            holding = held != null,
            selected = selected,
            busy = screen.busy,
            advancedMode = state.settings.advancedMode,
            compact = wide,
        )
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (wide) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Header(Modifier.weight(1f))
                actions()
            }
        } else {
            Header(Modifier.fillMaxWidth())
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .glass(cornerRadius = 20.dp, tint = GlassTint.Clear)
                .padding(8.dp),
        ) {
            CreatureGrid(
                slots = box.slots,
                pageKey = screen.boxIndex,
                slideDirection = screen.boxSlideDirection,
                cursor = screen.focusedBoxSlot,
                held = held,
                heldIndex = screen.heldFrom?.takeIf { it.box == box.index }?.slot,
                reduceMotion = state.settings.reduceMotion,
                inputActive = state.dialog == null && !state.detailSheetOpen && !screen.busy,
                onFocus = { vm.onGameBoxCellFocused(it) },
                onTap = { vm.onGameBoxCellTapped(it) },
                onConfirm = { vm.onCellConfirm() },
                onPickUp = { vm.toggleGamePickup(SlotRef(box.index, it)) },
                onDrop = { vm.dropGameHeldOnBox(it) },
                onSwipe = { vm.changeGameBox(it) },
                modifier = Modifier.fillMaxSize(),
                verdicts = boxVerdicts,
                gameCode = contents.gameCode,
            )
        }

        if (!wide) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { actions() }
    }
}

/**
 * Mover, Transferir, Copiar, Banco and (advanced mode) Editar: the same actions as the creature menu.
 * They wrap onto a second line instead of squeezing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreatureActions(
    vm: AppViewModel,
    gameId: String,
    holding: Boolean,
    selected: SelectedPokemon?,
    busy: Boolean,
    advancedMode: Boolean,
    compact: Boolean = false,
) {
    val enabled = selected != null && !busy
    val slot = selected?.slotRef

    @Composable
    fun Action(label: String, icon: SdIcon, enabled: Boolean, onClick: () -> Unit) {
        if (compact) {
            SdIconButton(icon, label, onClick, Modifier.size(44.dp), enabled = enabled)
        } else {
            ActionChip(label, icon, enabled = enabled, onClick = onClick)
        }
    }
    HoldableActions(holding, onCancel = { vm.cancelGamePickup() }, enabled = !busy) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Action(tr("Mover"), SdIcon.Move, enabled = enabled && slot != null) { slot?.let(vm::toggleGamePickup) }
            Action(tr("Transferir"), SdIcon.Swap, enabled = enabled) { vm.startTransfer() }
            Action(tr("Copiar"), SdIcon.Copy, enabled = enabled) { vm.startCopy() }
            Action(tr("Banco"), SdIcon.Bank, enabled = enabled) { vm.requestDepositSelected() }
            if (advancedMode) {
                Action(tr("Editar"), SdIcon.Edit, enabled = enabled && slot != null) { slot?.let { vm.openEdit(gameId, it) } }
            }
        }
    }
}

/**
 * The row of [actions], or a cancel button in its place while a creature is held. The row keeps its room, so the
 * grid next to it stays still under the finger.
 */
@Composable
internal fun HoldableActions(holding: Boolean, onCancel: () -> Unit, enabled: Boolean, actions: @Composable () -> Unit) {
    Box(contentAlignment = Alignment.Center) {
        Box(if (holding) Modifier.hiddenButMeasured() else Modifier) { actions() }
        if (holding) ActionChip(tr("Cancelar"), SdIcon.Close, enabled = enabled, onClick = onCancel)
    }
}

/** Takes its place but cannot be seen, touched, focused or read aloud. */
private fun Modifier.hiddenButMeasured(): Modifier = this
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {}
    }

@Composable
internal fun ActionChip(
    label: String,
    icon: SdIcon,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.5f)
            .sdClickable(enabled = enabled, onClick = onClick)
            .glassCell(cornerRadius = 24.dp)
            .height(44.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SdIconImage(icon, Modifier.size(18.dp), tint = SaveDexColors.Ink)
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = SaveDexColors.Ink,
            maxLines = 1,
        )
    }
}

@Composable
private fun PartyTab(
    state: AppUiState,
    vm: AppViewModel,
    gameId: String,
    contents: SaveContents,
    roomy: Boolean,
    actionsInline: Boolean,
    verdicts: Map<SlotRef, LegalityVerdict>,
) {
    val screen = state.gameScreen
    val party = contents.party
    PrefetchBattleSprites(contents.gameCode, party)
    val selected = state.selectedPokemon?.takeIf {
        it.sourceGameId == gameId && it.slotRef?.box == SlotRef.PARTY
    }
    val requesters = remember(party.size) { List(party.size) { FocusRequester() } }
    val inputActive = state.dialog == null && !state.detailSheetOpen && !screen.busy

    val gamepad = usingGamepad()
    LaunchedEffect(inputActive, gamepad) {
        if (inputActive && requesters.isNotEmpty()) {
            withFrameNanos { }
            runCatching { requesters[screen.focusedPartyIndex.coerceIn(0, requesters.lastIndex)].requestFocus() }
        }
    }

    val actions: @Composable () -> Unit = {
        CreatureActions(
            vm = vm,
            gameId = gameId,
            holding = screen.heldFrom != null,
            selected = selected,
            busy = screen.busy,
            advancedMode = state.settings.advancedMode,
            compact = actionsInline,
        )
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .glass(cornerRadius = GlassCapsule, tint = GlassTint.Regular)
                    .padding(horizontal = 18.dp, vertical = 6.dp),
            ) {
                Text(
                    text = tr("Equipo de {0}", contents.trainerName),
                    style = MaterialTheme.typography.titleMedium,
                    color = SaveDexColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = screen.heldInfo?.let { tr("Moviendo a {0}", it.displayName()) } ?: tr("{0} de 6", party.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = SaveDexColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (actionsInline) actions()
        }
        if (!actionsInline) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { actions() }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (party.isEmpty()) {
                SdPanel(Modifier.fillMaxWidth()) {
                    Text(
                        text = tr("El equipo está vacío."),
                        style = MaterialTheme.typography.bodyLarge,
                        color = SaveDexColors.Ink,
                    )
                }
            }
            // A creature brought from a box can swap places with a member, or join them here.
            if (screen.heldFrom?.box?.let { it != SlotRef.PARTY } == true && party.size < PARTY_SIZE) {
                SdButton(
                    text = tr("Añadir al equipo"),
                    onClick = {
                        // This button is about to go: leave the focus on the party, not on the back arrow.
                        requesters.getOrNull(screen.focusedPartyIndex)?.let { runCatching { it.requestFocus() } }
                        vm.onPartyTapped(party.size)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = SdIcon.Add,
                    style = SdButtonStyle.Secondary,
                )
            }
            val perRow = if (roomy) 2 else 1
            party.indices.chunked(perRow).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { index ->
                        PartyCard(
                            info = party[index],
                            index = index,
                            verdict = verdicts[SlotRef(SlotRef.PARTY, index)],
                            selected = index == screen.focusedPartyIndex,
                            lifted = screen.heldFrom == SlotRef(SlotRef.PARTY, index),
                            requester = requesters[index],
                            gameCode = contents.gameCode,
                            vm = vm,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size < perRow) {
                        Box(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartyCard(
    info: PokemonInfo,
    index: Int,
    verdict: LegalityVerdict?,
    selected: Boolean,
    lifted: Boolean,
    requester: FocusRequester,
    gameCode: String,
    vm: AppViewModel,
    modifier: Modifier = Modifier,
) {
    val inputModeManager = LocalInputModeManager.current
    Row(
        modifier = modifier
            .height(PartyCardHeight)
            .focusRequester(requester)
            .onFocusChanged { if (it.isFocused) vm.onPartyFocused(index) }
            .sdClickable(onLongClick = { vm.toggleGamePickup(SlotRef(SlotRef.PARTY, index)) }) {
                // A on the gamepad confirms (drop or quick actions); a finger just selects or drops.
                if (inputModeManager.inputMode == InputMode.Keyboard) vm.onCellConfirm() else vm.onPartyTapped(index)
            }
            .glassCell(cornerRadius = 20.dp, selected = selected || lifted)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(64.dp)) {
            CreatureSprite(info = info, modifier = Modifier.size(64.dp), gameCode = gameCode)
            if (verdict != null) {
                LegalityMark(
                    verdict = verdict,
                    size = 16.dp,
                    modifier = Modifier.align(Alignment.TopStart),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = info.displayName(),
                    style = MaterialTheme.typography.titleMedium,
                    color = SaveDexColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (info.shiny) ShinyMark(Modifier.size(12.dp))
            }
            Text(
                text = tr("Nv. {0} · {1}", info.level, genderSymbol(info.gender)),
                style = MaterialTheme.typography.bodySmall,
                color = SaveDexColors.Ink,
                maxLines = 1,
            )
            FlowRow(
                modifier = Modifier.padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                info.types.forEach { TypeChip(it, compact = true) }
            }
        }
    }
}
