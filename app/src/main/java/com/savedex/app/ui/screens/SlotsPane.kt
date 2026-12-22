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
import com.savedex.app.whereLabel
import com.savedex.app.ui.components.SdButton
import com.savedex.app.ui.components.SdButtonStyle
import com.savedex.app.ui.components.SdIcon
import com.savedex.app.ui.components.SdPanel
import com.savedex.app.ui.components.glassCell
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.core.domain.SaveSlot
import com.savedex.core.domain.slotLabel
import com.savedex.core.domain.tr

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
                    text = tr("Aquí puedes tener varias partidas de este juego. El emulador usa la activa; al pulsar Jugar en otra, pasa a ser la activa."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SaveDexColors.Ink,
                )
                SdButton(
                    text = tr("Nueva partida"),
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
                        text = tr("Todavía no hay partidas de este juego."),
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
                            text = if (versions == null) tr("Cargando el historial…") else tr("Esta partida aún no tiene copias."),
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
                                text = tr("Copia del {0}", date),
                                style = MaterialTheme.typography.bodyMedium,
                                color = SaveDexColors.Ink,
                                modifier = Modifier.weight(1f),
                            )
                            SdButton(
                                text = tr("Restaurar"),
                                onClick = { vm.requestRestoreVersion(slot, version.id, date) },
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
    val several = (state.familyOf(slot.gameId)?.members?.size ?: 1) > 1
    val where = state.games.firstOrNull { several && it.id == slot.gameId }?.whereLabel()
    val elsewhere = slot.gameId != state.gameScreen.gameId
    SdPanel(Modifier.fillMaxWidth().onFocusChanged { if (it.hasFocus) vm.focusSlot(slot.id) }) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = slotLabel(slot.name),
                style = MaterialTheme.typography.titleLarge,
                color = SaveDexColors.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (slot.isActive && !elsewhere) {
                Text(
                    text = if (several) tr("Abierta") else tr("Activa"),
                    style = MaterialTheme.typography.labelMedium,
                    color = SaveDexColors.InkOnBright,
                    modifier = Modifier
                        .background(SaveDexColors.Gold, CircleShape)
                        .border(1.dp, SaveDexColors.GoldDeep, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
        if (where != null) {
            Text(
                text = where,
                style = MaterialTheme.typography.titleSmall,
                color = SaveDexColors.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val summary = when {
            preview == null -> null
            preview.isNewGame -> tr("Nueva partida · guarda en el juego para empezar")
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
                text = tr("Jugar"),
                onClick = { vm.playSlot(slot.gameId, slot.id) },
                enabled = enabled,
                icon = SdIcon.Play,
            )
            if (slot.isActive && elsewhere) {
                SdButton(
                    text = tr("Abrir"),
                    onClick = { vm.openSibling(slot.gameId) },
                    enabled = enabled,
                    icon = SdIcon.Box,
                )
            }
            if (slot.isActive) {
                SdButton(
                    text = tr("Copiar ahora"),
                    onClick = { vm.backupActiveSlot(slot) },
                    enabled = enabled,
                    icon = SdIcon.Save,
                )
            } else {
                SdButton(
                    text = tr("Activar"),
                    onClick = { vm.requestActivateSlot(slot) },
                    enabled = enabled,
                    icon = SdIcon.Swap,
                )
            }
            SdButton(
                text = if (expanded) tr("Ocultar historial") else tr("Historial"),
                onClick = { vm.toggleSlotHistory(slot.id) },
                style = SdButtonStyle.Secondary,
                icon = SdIcon.History,
            )
            SdButton(
                text = tr("Renombrar"),
                onClick = { vm.openRenameSlotDialog(slot) },
                style = SdButtonStyle.Ghost,
                enabled = enabled,
                icon = SdIcon.Edit,
            )
            SdButton(
                text = tr("Borrar"),
                onClick = { vm.requestDeleteSlot(slot) },
                style = SdButtonStyle.Danger,
                enabled = enabled,
                icon = SdIcon.Trash,
            )
        }
    }
}
