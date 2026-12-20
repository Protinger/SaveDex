package com.savedex.app.ui.screens

import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.savedex.app.AppUiState
import com.savedex.app.AppViewModel
import com.savedex.app.audio.LocalSoundPlayer
import com.savedex.app.audio.Sfx
import com.savedex.app.display.DisplayLayout
import com.savedex.app.settings.ScreenMode
import com.savedex.app.ui.components.SdButton
import com.savedex.app.ui.components.SdButtonStyle
import com.savedex.app.ui.components.SdIcon
import com.savedex.app.ui.components.SdPanel
import com.savedex.app.ui.components.SdSlider
import com.savedex.app.ui.components.SdTabs
import com.savedex.app.ui.components.SdToggle
import com.savedex.app.ui.components.SdTopBar
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.core.data.access.StorageAccess

private val BackupChoices = listOf(0, 6, 12, 24)
private const val PREVIEW_GAP_MILLIS = 140L

@Composable
internal fun SettingsScreen(
    state: AppUiState,
    vm: AppViewModel,
    layout: DisplayLayout,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SdTopBar(title = "Ajustes", onBack = { vm.navigateBack() })
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ScreensSection(state, vm, layout)
            SoundSection(state, vm)
            MotionSection(state, vm)
            IconsSection(state, vm)
            BackupSection(state, vm)
            AdvancedSection(state, vm)
            StorageSection(state)
            AboutSection()
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    SdPanel(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = SaveDexColors.Ink)
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
private fun Note(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = SaveDexColors.Ink)
}

@Composable
private fun ScreensSection(state: AppUiState, vm: AppViewModel, layout: DisplayLayout) {
    Section("Pantallas") {
        SdTabs(
            options = listOf("Automático", "Una", "Dos"),
            selected = state.settings.screenMode.ordinal,
            onSelect = { index -> vm.updateSettings { it.copy(screenMode = ScreenMode.entries[index]) } },
        )
        Note(
            when {
                !layout.secondaryAvailable ->
                    "Se detecta una sola pantalla. \"Dos pantallas\" se usará en cuanto haya una segunda."
                layout.dual -> "Segunda pantalla detectada: se están usando las dos."
                else -> "Segunda pantalla detectada, ahora mismo sin usar."
            },
        )
        if (layout.secondaryAvailable) {
            SdToggle(
                checked = state.settings.swapScreens,
                onCheckedChange = { on -> vm.updateSettings { it.copy(swapScreens = on) } },
                label = "Intercambiar pantallas",
                description = "Cambia de sitio el escaparate y los controles.",
            )
        }
    }
}

@Composable
private fun SoundSection(state: AppUiState, vm: AppViewModel) {
    val player = LocalSoundPlayer.current
    val lastPreview = remember { longArrayOf(0L) }
    // Stable lambdas: the slider restarts its drag gesture whenever its callback changes.
    val onEffects = remember(vm, player) {
        { value: Float ->
            vm.updateSettings { it.copy(sfxVolume = value) }
            // Apply at once so the preview is heard at the new level.
            player.setVolumes(value, vm.uiState.value.settings.musicVolume)
            val now = SystemClock.uptimeMillis()
            if (now - lastPreview[0] >= PREVIEW_GAP_MILLIS) {
                lastPreview[0] = now
                player.play(Sfx.Confirm)
            }
        }
    }
    val onMusic = remember(vm) { { value: Float -> vm.updateSettings { it.copy(musicVolume = value) } } }

    Section("Sonido") {
        SdSlider(value = state.settings.sfxVolume, onValueChange = onEffects, label = "Efectos")
        SdSlider(value = state.settings.musicVolume, onValueChange = onMusic, label = "Música")
        Note("La música calla si ya tienes otra sonando en la consola.")
    }
}

@Composable
private fun MotionSection(state: AppUiState, vm: AppViewModel) {
    Section("Movimiento") {
        SdToggle(
            checked = state.settings.reduceMotion,
            onCheckedChange = { on -> vm.updateSettings { it.copy(reduceMotion = on) } },
            label = "Reducir movimiento",
            description = "Fondo quieto, sin rebotes ni entradas animadas.",
        )
    }
}

@Composable
private fun IconsSection(state: AppUiState, vm: AppViewModel) {
    val download = state.spriteDownload
    val online = state.settings.onlineSprites
    Section("Iconos de las criaturas") {
        SdToggle(
            checked = online,
            onCheckedChange = { on -> vm.updateSettings { it.copy(onlineSprites = on) } },
            label = "Iconos en línea",
            description = "Se descargan de internet cuando hacen falta y se guardan en la consola.",
        )
        if (download.running) {
            val fraction = if (download.total > 0) download.done.toFloat() / download.total else 0f
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(CircleShape)
                    .background(SaveDexColors.Ink.copy(alpha = 0.18f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .height(12.dp)
                        .background(SaveDexColors.Primary),
                )
            }
            Note("Descargando: ${download.done} de ${download.total}")
            SdButton(
                text = "Cancelar descarga",
                onClick = { vm.cancelSpriteDownload() },
                style = SdButtonStyle.Secondary,
                icon = SdIcon.Close,
            )
        } else {
            SdButton(
                text = "Descargar todos",
                onClick = { vm.downloadAllSprites() },
                enabled = online,
                icon = SdIcon.Download,
            )
            if (!online) Note("Activa \"Iconos en línea\" para poder descargarlos.")
        }
        if (download.failed > 0) {
            Note("No se pudieron descargar ${download.failed}. Puedes volver a intentarlo más tarde.")
        }
        Note("Guardados en la consola: ${formatBytes(download.cachedBytes)}")
        SdButton(
            text = "Borrar iconos guardados",
            onClick = { vm.requestClearSpriteCache() },
            enabled = download.cachedBytes > 0 && !download.running,
            style = SdButtonStyle.Ghost,
            icon = SdIcon.Trash,
        )
    }
}

@Composable
private fun BackupSection(state: AppUiState, vm: AppViewModel) {
    Section("Copias automáticas") {
        SdTabs(
            options = listOf("Nunca", "6 h", "12 h", "24 h"),
            selected = BackupChoices.indexOf(state.settings.autoBackupHours),
            onSelect = { index -> vm.updateSettings { it.copy(autoBackupHours = BackupChoices[index]) } },
        )
        Note(
            "Cada cierto tiempo SaveDex guarda una copia de las partidas que hayan cambiado. " +
                "Se hace en la consola, sin conexión y sin gastar batería cuando está baja.",
        )
    }
}

@Composable
private fun AdvancedSection(state: AppUiState, vm: AppViewModel) {
    Section("Avanzado") {
        SdToggle(
            checked = state.settings.advancedMode,
            onCheckedChange = { on -> vm.updateSettings { it.copy(advancedMode = on) } },
            label = "Modo avanzado",
            description = "Editar Pokémon, ver si son legales y corregirlos.",
        )
        Note(
            "Las criaturas creadas o modificadas pueden no ser admitidas en juegos en línea ni en intercambios. " +
                "Úsalo sabiendo lo que haces.",
        )
    }
}

@Composable
private fun StorageSection(state: AppUiState) {
    val pickers = LocalStoragePickers.current
    Section("Acceso al almacenamiento") {
        val canRequestAll = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        Note(
            when (state.storageAccess) {
                is StorageAccess.Full -> "Concedido: SaveDex puede leer y escribir las partidas de la consola."
                is StorageAccess.Scoped -> "Limitado a la carpeta que elegiste."
                StorageAccess.Unavailable -> "Sin acceso todavía. Puedes añadir archivos sueltos igualmente."
            },
        )
        if (canRequestAll && state.storageAccess !is StorageAccess.Full) {
            SdButton(text = "Permitir acceso a los archivos", onClick = pickers.allFiles, icon = SdIcon.Search)
        }
        SdButton(
            text = "Elegir carpeta",
            onClick = pickers.folder,
            style = SdButtonStyle.Secondary,
            icon = SdIcon.Box,
        )
    }
}

@Composable
private fun AboutSection() {
    Section("Acerca de") {
        Note("SaveDex es software libre, con licencia GPLv3.")
        Note("La lectura y escritura de partidas usa PKHeX.Core, de kwsch (GPLv3).")
        Note("Los iconos opcionales proceden del repositorio de sprites de PokeAPI y no se incluyen en la aplicación.")
        Note(
            "Los sprites de entrenador se descargan al usarse de los proyectos pret y de Pokémon Showdown, " +
                "igual que los iconos de las criaturas, de PokeAPI.",
        )
        Note("La tipografía SaveDex Pixel deriva de Press Start 2P (licencia SIL OFL 1.1).")
        Note(
            "Herramienta no oficial. No está afiliada, respaldada ni patrocinada por Nintendo, The Pokémon Company, " +
                "Game Freak ni Creatures.",
        )
    }
}
