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
import com.savedex.app.ui.components.GlassCapsule
import com.savedex.app.ui.components.GlassTint
import com.savedex.app.ui.components.glass
import com.savedex.app.ui.components.SdIcon
import com.savedex.app.ui.components.SdIconButton
import com.savedex.app.ui.components.SdTopBar
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.core.domain.BankRepository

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

        @Composable
        fun Actions() {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (held != null) {
                    ActionChip("Cancelar", SdIcon.Close, enabled = !bank.busy) { vm.cancelBankPickup() }
                } else {
                    ActionChip("A un juego", SdIcon.Swap, enabled = selected != null && !bank.busy) {
                        vm.openWithdrawDialog()
                    }
                    ActionChip("Mover", SdIcon.Move, enabled = selected != null && !bank.busy) {
                        selected?.let { vm.toggleBankPickup(it.box, it.slot) }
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
                SdIconButton(SdIcon.Left, "Caja anterior (L)", { vm.changeBankBox(-1) })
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
                        text = "Caja ${bank.boxIndex + 1} de ${BankRepository.BOXES}",
                        style = MaterialTheme.typography.titleMedium,
                        color = SaveDexColors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (held != null) {
                            "Moviendo a ${held.displayName()}"
                        } else {
                            "${boxEntries.size}/${BankRepository.SLOTS_PER_BOX} · ${entries.size} en total"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SaveDexColors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                SdIconButton(SdIcon.Right, "Caja siguiente (R)", { vm.changeBankBox(1) })
            }
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SdTopBar(title = "Banco SaveDex", onBack = { vm.navigateBack() })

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
                Actions()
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
                        "El banco está vacío. Envía criaturas desde las cajas de un juego para guardarlas aquí."
                    selected != null ->
                        "${selected.info.displayName()} · Nv. ${selected.info.level} · llegó de " +
                            "${selected.originGame} el ${formatDateTime(selected.depositedAtEpochMillis)}"
                    else -> "Elige una criatura para ver de dónde vino."
                },
                style = MaterialTheme.typography.bodySmall,
                color = SaveDexColors.Ink,
                textAlign = TextAlign.Center,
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
