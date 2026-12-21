package com.savedex.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savedex.app.AppUiState
import com.savedex.app.AppViewModel
import com.savedex.app.slotContents
import com.savedex.app.ui.components.SdButton
import com.savedex.app.ui.components.SdButtonStyle
import com.savedex.app.ui.components.SdIcon
import com.savedex.app.ui.components.SdPanel
import com.savedex.app.ui.components.glassCell
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.core.domain.SaveSlot

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SlotsPane(state: AppUiState, vm: AppViewModel, modifier: Modifier = Modifier) {
    val screen = state.gameScreen
    val slots = screen.slots
    val enabled = !screen.busy

    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(4.dp),
    ) {
        item(key = "header") {
            SdPanel(Modifier.fillMaxWidth()) {
                Text(
                    text = "Cada slot es una partida aparte de este juego. La activa es la que usa el emulador. Con Jugar se activa y se abre el emulador.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SaveDexColors.Ink,
                )
                SdButton(
                    text = "Nuevo slot",
                    onClick = { vm.openCreateSlotDialog() },
                    enabled = enabled,
                    icon = SdIcon.Add,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        if (slots.isEmpty()) {
            item(key = "empty") {
                SdPanel(Modifier.fillMaxWidth()) {
                    Text(
                        text = "Todavía no hay slots para este juego.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = SaveDexColors.Ink,
                    )
                }
            }
        }
        slots.forEach { slot ->
            val expanded = screen.expandedSlotId == slot.id
            item(key = "slot-${slot.id}") {
                SlotCard(slot = slot, state = state, expanded = expanded, enabled = enabled, vm = vm)
            }
            if (expanded) {
                val versions = screen.versionsBySlot[slot.id]
                if (versions.isNullOrEmpty()) {
                    item(key = "no-versions-${slot.id}") {
                        Text(
                            text = if (versions == null) "Cargando el historial…" else "Este slot aún no tiene copias.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SaveDexColors.Ink,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp)
                                .glassCell(cornerRadius = 20.dp)
                                .padding(14.dp),
                        )
                    }
                } else {
                    val ordered = versions.sortedByDescending { it.timestampEpochMillis }
                    items(ordered, key = { "version-${it.id}" }) { version ->
                        val date = formatDateTime(version.timestampEpochMillis)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp)
                                .glassCell(cornerRadius = 22.dp)
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Copia del $date",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SaveDexColors.Ink,
                                modifier = Modifier.weight(1f),
                            )
                            SdButton(
                                text = "Restaurar",
                                onClick = { vm.requestRestoreVersion(slot.id, version.id, date) },
                                style = SdButtonStyle.Secondary,
                                enabled = enabled,
                                icon = SdIcon.History,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SlotCard(slot: SaveSlot, state: AppUiState, expanded: Boolean, enabled: Boolean, vm: AppViewModel) {
    val preview = state.slotPreviews[slot.id]
    SdPanel(Modifier.fillMaxWidth().onFocusChanged { if (it.hasFocus) vm.focusSlot(slot.id) }) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = slot.name,
                style = MaterialTheme.typography.titleLarge,
                color = SaveDexColors.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (slot.isActive) {
                Text(
                    text = "Activa",
                    style = MaterialTheme.typography.labelMedium,
                    color = SaveDexColors.InkOnBright,
                    modifier = Modifier
                        .background(SaveDexColors.Gold, CircleShape)
                        .border(1.dp, SaveDexColors.GoldDeep, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
        val summary = when {
            preview == null -> null
            preview.isNewGame -> "Nueva partida · guarda en el juego para empezar"
            else -> state.slotContents(slot)?.let { c ->
                listOf(c.trainerName, c.playTime, preview.savedAtMillis?.let(::formatDateTime))
                    .filter { !it.isNullOrBlank() }.joinToString(" · ")
            }
        }
        if (!summary.isNullOrBlank()) {
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = SaveDexColors.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SdButton(
                text = "Jugar",
                onClick = { vm.playSlot(slot.gameId, slot.id) },
                enabled = enabled,
                icon = SdIcon.Play,
            )
            if (slot.isActive) {
                SdButton(
                    text = "Copiar ahora",
                    onClick = { vm.backupActiveSlot() },
                    enabled = enabled,
                    icon = SdIcon.Save,
                )
            } else {
                SdButton(
                    text = "Activar",
                    onClick = { vm.requestActivateSlot(slot) },
                    enabled = enabled,
                    icon = SdIcon.Swap,
                )
            }
            SdButton(
                text = if (expanded) "Ocultar historial" else "Historial",
                onClick = { vm.toggleSlotHistory(slot.id) },
                style = SdButtonStyle.Secondary,
                icon = SdIcon.History,
            )
            SdButton(
                text = "Renombrar",
                onClick = { vm.openRenameSlotDialog(slot) },
                style = SdButtonStyle.Ghost,
                enabled = enabled,
                icon = SdIcon.Edit,
            )
            SdButton(
                text = "Borrar",
                onClick = { vm.requestDeleteSlot(slot) },
                style = SdButtonStyle.Danger,
                enabled = enabled,
                icon = SdIcon.Trash,
            )
        }
    }
}
