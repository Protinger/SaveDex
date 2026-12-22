package com.savedex.app.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savedex.app.AppUiState
import com.savedex.app.AppViewModel
import com.savedex.app.i18n.gameTitle
import com.savedex.app.ui.components.SdButton
import com.savedex.app.ui.components.SdButtonStyle
import com.savedex.app.ui.components.SdIcon
import com.savedex.app.ui.components.SdIconButton
import com.savedex.app.ui.components.SdIconImage
import com.savedex.app.ui.components.SdLoading
import com.savedex.app.ui.components.SdPanel
import com.savedex.app.ui.components.SdTopBar
import com.savedex.app.ui.components.glassCell
import com.savedex.app.ui.components.sdClickable
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.core.data.access.StorageAccess
import com.savedex.core.data.scan.DetectedSave
import com.savedex.core.domain.Emulator
import com.savedex.core.domain.RealPaths
import com.savedex.core.domain.tr

@Composable
internal fun AddGameScreen(state: AppUiState, vm: AppViewModel, modifier: Modifier = Modifier) {
    val addGame = state.addGame
    var showManual by rememberSaveable { mutableStateOf(false) }

    Column(modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SdTopBar(title = tr("Añadir partidas"), onBack = { vm.navigateBack() })

        val body = Modifier.fillMaxWidth().weight(1f)
        val nothingListed = addGame.detectedSaves.isEmpty()
        when {
            addGame.scanning -> Box(body, contentAlignment = Alignment.Center) {
                SdLoading(text = addGame.scanProgressText ?: tr("Buscando partidas…"))
            }
            state.storageAccess == StorageAccess.Unavailable && nothingListed ->
                AccessRequest(state, vm, body)
            nothingListed -> NothingFound(state, vm, body)
            else -> DetectedList(state, vm, showManual, { showManual = !showManual }, body)
        }
    }
}

/** A centred panel that scrolls when the screen is short. */
@Composable
private fun CenteredPanel(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) {
        SdPanel(Modifier.widthIn(max = 560.dp).fillMaxWidth().staggerIn(0)) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun PanelText(title: String, body: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        color = SaveDexColors.Ink,
        textAlign = TextAlign.Center,
    )
    Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
        color = SaveDexColors.Ink,
        textAlign = TextAlign.Center,
    )
}

/** Android hides every app's private folder from the others, whatever access the user grants. */
@Composable
private fun PrivateFolderNote() {
    Text(
        text = tr("Android no deja leer la carpeta privada de otra app (Android/data). Si tu emulador guarda ahí, " +
            "cambia en sus ajustes la carpeta de partidas a una normal, como Roms, y vuelve a buscar."),
        style = MaterialTheme.typography.bodySmall,
        color = SaveDexColors.Ink,
        textAlign = TextAlign.Center,
    )
}

/** Takes the d-pad focus when it appears, so A does the obvious thing. */
private fun Modifier.initialFocus(): Modifier = composed {
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { requester.requestFocus() }
    }
    focusRequester(requester)
}

private val canRequestAllFiles: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

@Composable
private fun AccessRequest(state: AppUiState, vm: AppViewModel, modifier: Modifier) {
    val pickers = LocalStoragePickers.current
    CenteredPanel(modifier) {
        PanelText(
            tr("¿Dónde están tus partidas?"),
            tr("Para encontrar los guardados de tus emuladores, SaveDex necesita permiso para leerlos. " +
                "Elige cuánto quieres abrirle. Nada sale del dispositivo."),
        )
        if (canRequestAllFiles) {
            SdButton(
                text = tr("Permitir acceso a los archivos"),
                onClick = pickers.allFiles,
                modifier = Modifier.fillMaxWidth().initialFocus(),
                icon = SdIcon.Search,
            )
        }
        SdButton(
            text = tr("Elegir solo una carpeta"),
            onClick = pickers.folder,
            modifier = Modifier.fillMaxWidth(),
            style = if (canRequestAllFiles) SdButtonStyle.Secondary else SdButtonStyle.Primary,
            icon = SdIcon.Box,
        )
        ManualImport(state, vm, pickers)
    }
}

@Composable
private fun NothingFound(state: AppUiState, vm: AppViewModel, modifier: Modifier) {
    val pickers = LocalStoragePickers.current
    CenteredPanel(modifier) {
        PanelText(
            tr("No se ha encontrado ninguna partida"),
            if (state.storageAccess is StorageAccess.Scoped) {
                tr("En la carpeta elegida no hay guardados reconocibles. Guarda dentro del juego, comprueba que " +
                    "es la carpeta del emulador o elige otra.")
            } else {
                tr("Guarda al menos una vez dentro del juego (no solo un estado rápido del emulador) y vuelve a " +
                    "buscar. Si tu emulador usa otra carpeta, elígela o añade el archivo suelto.")
            },
        )
        PrivateFolderNote()
        SdButton(
            text = tr("Buscar otra vez"),
            onClick = { vm.scanForSaves() },
            modifier = Modifier.fillMaxWidth().initialFocus(),
            icon = SdIcon.Refresh,
        )
        SdButton(
            text = tr("Elegir una carpeta"),
            onClick = pickers.folder,
            modifier = Modifier.fillMaxWidth(),
            style = SdButtonStyle.Secondary,
            icon = SdIcon.Box,
        )
        if (state.storageAccess !is StorageAccess.Full && canRequestAllFiles) {
            SdButton(
                text = tr("Permitir acceso a los archivos"),
                onClick = pickers.allFiles,
                modifier = Modifier.fillMaxWidth(),
                style = SdButtonStyle.Secondary,
                icon = SdIcon.Search,
            )
        }
        ManualImport(state, vm, pickers)
    }
}

/** One file picked by hand, tagged with the emulator that writes it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualImport(state: AppUiState, vm: AppViewModel, pickers: StoragePickers, reveal: Boolean = false) {
    // The last step sits below the fold on short screens: scroll to it once an emulator is chosen, and also at
    // once when the user has just asked for this section.
    val lastStep = remember { BringIntoViewRequester() }
    val shownFor = remember { mutableStateOf(state.addGame.manualEmulator.takeUnless { reveal }) }
    LaunchedEffect(state.addGame.manualEmulator) {
        if (shownFor.value == state.addGame.manualEmulator) return@LaunchedEffect
        shownFor.value = state.addGame.manualEmulator
        withFrameNanos { }
        lastStep.bringIntoView()
    }
    Text(
        text = tr("O añade un archivo suelto. ¿De qué emulador es?"),
        style = MaterialTheme.typography.titleSmall,
        color = SaveDexColors.Ink,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Emulator.entries.forEach { emulator ->
            val chosen = state.addGame.manualEmulator == emulator
            Row(
                modifier = Modifier
                    .sdClickable { vm.setManualEmulator(emulator) }
                    .glassCell(cornerRadius = 24.dp, selected = chosen)
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (chosen) SdIconImage(SdIcon.Check, Modifier.size(14.dp), tint = SaveDexColors.Ink)
                Text(
                    text = emulator.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    color = SaveDexColors.Ink,
                )
            }
        }
    }
    SdButton(
        text = tr("Elegir archivo"),
        onClick = pickers.saveFile,
        modifier = Modifier.bringIntoViewRequester(lastStep),
        style = SdButtonStyle.Secondary,
        icon = SdIcon.Save,
    )
}

@Composable
private fun DetectedList(
    state: AppUiState,
    vm: AppViewModel,
    showManual: Boolean,
    onToggleManual: () -> Unit,
    modifier: Modifier,
) {
    val pickers = LocalStoragePickers.current
    val addGame = state.addGame
    val known = state.games.map { RealPaths.identity(it.realPath) }.toSet()
    val count = addGame.detectedSaves.count { it.realPath in addGame.selectedPaths && it.realPath !in known }

    LaunchedEffect(addGame.detectedSaves) {
        addGame.highlightedPath?.let(vm::highlightDetectedSave)
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(addGame.detectedSaves, key = { _, save -> save.realPath }) { index, save ->
                SaveRow(
                    save = save,
                    selected = save.realPath in addGame.selectedPaths,
                    added = RealPaths.identity(save.realPath) in known,
                    onToggle = { vm.toggleDetectedSelection(save.realPath) },
                    onFocus = { vm.highlightDetectedSave(save.realPath) },
                    modifier = Modifier.staggerIn(index).then(if (index == 0) Modifier.initialFocus() else Modifier),
                )
            }
            item {
                SdPanel(Modifier.fillMaxWidth()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = tr("¿Falta alguna?"),
                            style = MaterialTheme.typography.titleMedium,
                            color = SaveDexColors.Ink,
                        )
                        PrivateFolderNote()
                        SdButton(
                            text = tr("Elegir otra carpeta"),
                            onClick = pickers.folder,
                            style = SdButtonStyle.Secondary,
                            icon = SdIcon.Box,
                        )
                        if (showManual) {
                            ManualImport(state, vm, pickers, reveal = true)
                        } else {
                            SdButton(
                                text = tr("Añadir un archivo suelto"),
                                onClick = onToggleManual,
                                style = SdButtonStyle.Ghost,
                                icon = SdIcon.Save,
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SdIconButton(SdIcon.Refresh, tr("Buscar otra vez"), { vm.scanForSaves() })
            SdButton(
                text = when (count) {
                    0 -> tr("Marca alguna partida")
                    1 -> tr("Añadir 1 partida")
                    else -> tr("Añadir {0} partidas", count)
                },
                onClick = { vm.addSelectedDetectedSaves() },
                enabled = count > 0 && !addGame.adding,
                icon = SdIcon.Add,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SaveRow(
    save: DetectedSave,
    selected: Boolean,
    added: Boolean,
    onToggle: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier,
) {
    val contents = save.contents
    Row(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { if (it.hasFocus) onFocus() }
            // Already added rows stay focusable so the d-pad can still walk the list.
            .sdClickable { if (!added) onToggle() else onFocus() }
            .glassCell(cornerRadius = 22.dp, selected = selected && !added)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val box = RoundedCornerShape(8.dp)
        Box(
            modifier = Modifier
                .size(28.dp)
                .alpha(if (added) 0.5f else 1f)
                .clip(box)
                .background(if (selected || added) SaveDexColors.Primary else Color.White.copy(alpha = 0.4f))
                .border(1.dp, SaveDexColors.PrimaryDeep, box),
            contentAlignment = Alignment.Center,
        ) {
            if (selected || added) SdIconImage(SdIcon.Check, Modifier.size(18.dp), tint = Color.White)
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = gameTitle(contents.gameName).ifBlank { save.fileName },
                style = MaterialTheme.typography.titleMedium,
                color = SaveDexColors.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOf(contents.trainerName, save.emulator.displayName, contents.playTime)
                    .filter { it.isNotBlank() }
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = SaveDexColors.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${save.fileName} · ${formatDateTime(save.lastModifiedEpochMillis)}",
                style = MaterialTheme.typography.bodySmall,
                color = SaveDexColors.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (added) {
            SdIconImage(SdIcon.Check, Modifier.size(20.dp), tint = SaveDexColors.Ink)
            Text(
                text = tr("Añadida"),
                style = MaterialTheme.typography.labelMedium,
                color = SaveDexColors.Ink,
            )
        }
    }
}
