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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savedex.app.AppUiState
import com.savedex.app.AppViewModel
import com.savedex.app.i18n.gameTitle
import com.savedex.app.ui.components.GlassCapsule
import com.savedex.app.ui.components.GlassTint
import com.savedex.app.ui.components.glass
import com.savedex.app.ui.components.SdIcon
import com.savedex.app.ui.components.SdIconButton
import com.savedex.app.ui.components.SdTopBar
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.core.domain.BankRepository
import com.savedex.core.domain.tr

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BankScreen(state: AppUiState, vm: AppViewModel, modifier: Modifier = Modifier) {
    val bank = state.bank
    val entries = bank.entries
    val boxEntries = remember(entries, bank.boxIndex) {
        entries.filter { it.box == bank.boxIndex }.associateBy { it.slot }
    }
    val slots = remember(boxEntries) {
        List(BankRepository.SLOTS_PER_BOX) { boxEntries[it]?.info }
    }
    val held = bank.heldInfo
    val selected = state.selectedPokemon?.bankEntryId?.let { id -> entries.firstOrNull { it.id == id } }

    BoxWithConstraints(modifier = modifier.fillMaxSize().padding(8.dp)) {
        val inline = maxWidth >= 780.dp
        // As in a game's boxes: on the controls screen the actions share the row of the box header.
        val compactActions = maxWidth >= 460.dp

        @Composable
        fun IconActions() {
            val size = Modifier.size(44.dp)
            if (held != null) {
                SdIconButton(SdIcon.Close, tr("Cancelar"), { vm.cancelBankPickup() }, size, enabled = !bank.busy)
                return
            }
            val enabled = selected != null && !bank.busy
            SdIconButton(SdIcon.Move, tr("Mover"), { selected?.let { vm.toggleBankPickup(it.box, it.slot) } }, size, enabled)
            SdIconButton(SdIcon.Swap, tr("Enviar a una partida"), { vm.openWithdrawDialog() }, size, enabled)
            SdIconButton(SdIcon.Trash, tr("Liberar"), { selected?.let(vm::requestReleaseFromBank) }, size, enabled)
        }

        @Composable
        fun Actions() {
            HoldableActions(held != null, onCancel = { vm.cancelBankPickup() }, enabled = !bank.busy) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val enabled = selected != null && !bank.busy
                    ActionChip(tr("Enviar"), SdIcon.Swap, enabled = enabled) { vm.openWithdrawDialog() }
                    ActionChip(tr("Mover"), SdIcon.Move, enabled = enabled) {
                        selected?.let { vm.toggleBankPickup(it.box, it.slot) }
                    }
                    ActionChip(tr("Liberar"), SdIcon.Trash, enabled = enabled) {
                        selected?.let(vm::requestReleaseFromBank)
                    }
                }
            }
        }

        @Composable
        fun Header(headerModifier: Modifier) {
            Row(
                modifier = headerModifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SdIconButton(SdIcon.Left, tr("Caja anterior (L)"), { vm.changeBankBox(-1) })
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .glass(cornerRadius = GlassCapsule, tint = GlassTint.Regular)
                        .padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = tr("Caja {0} de {1}", bank.boxIndex + 1, BankRepository.BOXES),
                        style = MaterialTheme.typography.titleMedium,
                        color = SaveDexColors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (held != null) {
                            tr("Moviendo a {0}", held.displayName())
                        } else {
                            tr("{0}/{1} · {2} en total", boxEntries.size, BankRepository.SLOTS_PER_BOX, entries.size)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SaveDexColors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                SdIconButton(SdIcon.Right, tr("Caja siguiente (R)"), { vm.changeBankBox(1) })
                if (!inline && compactActions) IconActions()
            }
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SdTopBar(title = tr("Banco SaveDex"), onBack = { vm.navigateBack() })

            if (inline) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Header(Modifier.weight(1f))
                    Actions()
                }
            } else {
                Header(Modifier.fillMaxWidth())
                if (!compactActions) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Actions() }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .glass(cornerRadius = 20.dp, tint = GlassTint.Clear)
                    .padding(8.dp),
            ) {
                CreatureGrid(
                    slots = slots,
                    pageKey = bank.boxIndex,
                    slideDirection = bank.boxSlideDirection,
                    cursor = bank.focusedSlot,
                    held = held,
                    heldIndex = boxEntries.values.firstOrNull { it.id == bank.heldEntryId }?.slot,
                    reduceMotion = state.settings.reduceMotion,
                    inputActive = state.dialog == null && !state.detailSheetOpen && !bank.busy,
                    onFocus = { vm.onBankCellFocused(it) },
                    onTap = { vm.onBankCellTapped(it) },
                    onConfirm = { vm.onCellConfirm() },
                    onPickUp = { vm.toggleBankPickup(bank.boxIndex, it) },
                    onDrop = { vm.toggleBankPickup(bank.boxIndex, it) },
                    onSwipe = { vm.changeBankBox(it) },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Text(
                text = when {
                    entries.isEmpty() ->
                        tr("El banco está vacío. Envía Pokémon desde las cajas de un juego para guardarlos aquí.")
                    selected != null ->
                        tr("{0} · Nv. {1} · llegó de " +
                            "{2} el {3}", selected.info.displayName(), selected.info.level, gameTitle(selected.originGame), formatDateTime(selected.depositedAtEpochMillis))
                    else -> tr("Elige un Pokémon para ver de dónde vino.")
                },
                style = MaterialTheme.typography.bodySmall,
                color = SaveDexColors.Ink,
                textAlign = TextAlign.Center,
                // On a phone the text takes two lines: always, so the grid does not change size under the finger.
                minLines = if (compactActions) 1 else 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .glass(cornerRadius = 22.dp, tint = GlassTint.Regular)
                    .padding(horizontal = 18.dp, vertical = 8.dp),
            )

        }
    }
}
