package com.savedex.app.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.savedex.app.AppUiState
import com.savedex.app.AppViewModel
import com.savedex.app.audio.LocalSoundPlayer
import com.savedex.app.audio.Sfx
import com.savedex.app.display.DisplayLayout
import com.savedex.app.i18n.AppLanguage
import com.savedex.app.i18n.Languages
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
import com.savedex.core.data.backup.CloudBackup
import com.savedex.core.data.backup.CloudState
import com.savedex.core.domain.tr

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
        SdTopBar(title = tr("Ajustes"), onBack = { vm.navigateBack() })
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(LocalSettingsScroll.current)
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LanguageSection(state, vm)
            ScreensSection(state, vm, layout)
            SoundSection(state, vm)
            MotionSection(state, vm)
            IconsSection(state, vm)
            BackupSection(state, vm)
            ArchiveSection(vm)
            CloudSection(state, vm)
            AdvancedSection(state, vm)
            StorageSection(state)
            TutorialSection(vm)
            AboutSection()
        }
    }
}

/** Kept above the windows: the second screen's is made anew each time another app, like the file picker, comes back. */
internal val LocalSettingsScroll = staticCompositionLocalOf { ScrollState(0) }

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
private fun LanguageSection(state: AppUiState, vm: AppViewModel) {
    val language by Languages.current.collectAsState()
    val chosen = state.settings.language
    Section(tr("Idioma")) {
        SdButton(
            text = chosen?.endonym ?: tr("Automático: {0}", language.endonym),
            onClick = vm::chooseLanguage,
            style = SdButtonStyle.Secondary,
        )
        Note(tr("En automático SaveDex usa el idioma de tu dispositivo."))
        if (language == AppLanguage.PORTUGUESE) {
            Note(tr("Los nombres de Pokémon, movimientos y lugares salen en inglés: los juegos no están en portugués."))
        }
    }
}

@Composable
private fun ScreensSection(state: AppUiState, vm: AppViewModel, layout: DisplayLayout) {
    Section(tr("Pantallas")) {
        SdTabs(
            options = listOf(tr("Automático"), tr("Una"), tr("Dos")),
            selected = state.settings.screenMode.ordinal,
            onSelect = { index -> vm.updateSettings { it.copy(screenMode = ScreenMode.entries[index]) } },
        )
        Note(
            when {
                !layout.secondaryAvailable ->
                    tr("Se detecta una sola pantalla. \"Dos pantallas\" se usará en cuanto haya una segunda.")
                layout.dual -> tr("Segunda pantalla detectada: se están usando las dos.")
                else -> tr("Segunda pantalla detectada, ahora mismo sin usar.")
            },
        )
        if (layout.secondaryAvailable) {
            SdToggle(
                checked = state.settings.swapScreens,
                onCheckedChange = { on -> vm.updateSettings { it.copy(swapScreens = on) } },
                label = tr("Intercambiar pantallas"),
                description = tr("Cambia de sitio el escaparate y los controles."),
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

    Section(tr("Sonido")) {
        SdSlider(value = state.settings.sfxVolume, onValueChange = onEffects, label = tr("Efectos"))
        SdSlider(value = state.settings.musicVolume, onValueChange = onMusic, label = tr("Música"))
        Note(tr("La música calla si ya tienes otra sonando en el dispositivo."))
    }
}

@Composable
private fun MotionSection(state: AppUiState, vm: AppViewModel) {
    Section(tr("Movimiento")) {
        SdToggle(
            checked = state.settings.reduceMotion,
            onCheckedChange = { on -> vm.updateSettings { it.copy(reduceMotion = on) } },
            label = tr("Reducir movimiento"),
            description = tr("Fondo quieto, sin rebotes ni entradas animadas."),
        )
    }
}

@Composable
private fun IconsSection(state: AppUiState, vm: AppViewModel) {
    val download = state.spriteDownload
    val online = state.settings.onlineSprites
    Section(tr("Imágenes")) {
        SdToggle(
            checked = online,
            onCheckedChange = { on -> vm.updateSettings { it.copy(onlineSprites = on) } },
            label = tr("Imágenes en línea"),
            description = tr("Pokémon, personajes, lugares y medallas. Se descargan cuando hacen falta y se guardan en el dispositivo."),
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
            Note(tr("Descargando: {0} de {1}", download.done, download.total))
            SdButton(
                text = tr("Cancelar descarga"),
                onClick = { vm.cancelSpriteDownload() },
                style = SdButtonStyle.Secondary,
                icon = SdIcon.Close,
            )
        } else {
            SdButton(
                text = tr("Descargar todos los iconos"),
                onClick = { vm.downloadAllSprites() },
                enabled = online,
                icon = SdIcon.Download,
            )
            if (!online) Note(tr("Activa \"Imágenes en línea\" para poder descargarlos."))
        }
        if (download.failed > 0) {
            Note(tr("No se pudieron descargar {0}. Puedes volver a intentarlo más tarde.", download.failed))
        }
        Note(tr("Guardados en el dispositivo: {0}", formatBytes(download.cachedBytes)))
        SdButton(
            text = tr("Borrar iconos guardados"),
            onClick = { vm.requestClearSpriteCache() },
            enabled = download.cachedBytes > 0 && !download.running,
            style = SdButtonStyle.Ghost,
            icon = SdIcon.Trash,
        )
    }
}

@Composable
private fun BackupSection(state: AppUiState, vm: AppViewModel) {
    Section(tr("Copias automáticas")) {
        SdTabs(
            options = listOf(tr("Nunca"), "6 h", "12 h", "24 h"),
            selected = BackupChoices.indexOf(state.settings.autoBackupHours),
            onSelect = { index -> vm.updateSettings { it.copy(autoBackupHours = BackupChoices[index]) } },
        )
        Note(
            tr("Cada cierto tiempo SaveDex guarda una copia de las partidas que hayan cambiado. " +
                "Se hace en el dispositivo, sin conexión y sin gastar batería cuando está baja."),
        )
    }
}

@Composable
private fun ArchiveSection(vm: AppViewModel) {
    val pickers = LocalStoragePickers.current
    val context = LocalContext.current
    Section(tr("Todo en un ZIP")) {
        Note(
            tr("Un solo archivo con todas tus partidas, sus versiones y el banco. Sirve para cambiar de dispositivo o " +
                "reinstalar SaveDex sin perder nada."),
        )
        SdButton(text = tr("Guardar en un ZIP"), onClick = pickers.exportZip, icon = SdIcon.Save)
        SdButton(
            text = tr("Enviar a otra app"),
            onClick = { vm.shareLibrary { runCatching { context.startActivity(it) } } },
            style = SdButtonStyle.Secondary,
            icon = SdIcon.Right,
        )
        SdButton(
            text = tr("Recuperar de un ZIP"),
            onClick = pickers.importZip,
            style = SdButtonStyle.Secondary,
            icon = SdIcon.Download,
        )
    }
}

@Composable
private fun CloudSection(state: AppUiState, vm: AppViewModel) {
    val cloud = state.cloud
    Section(tr("Copia en la nube")) {
        if (cloud.connected) ConnectedCloud(cloud, vm) else NoCloud()
    }
}

@Composable
private fun NoCloud() {
    val pickers = LocalStoragePickers.current
    Note(
        tr("Elige dónde crear la copia: Google Drive o cualquier otra nube que aparezca en el selector de archivos. " +
            "SaveDex la pondrá al día sola, con Wi-Fi, cada vez que cambie algo."),
    )
    SdButton(text = tr("Conectar una nube"), onClick = pickers.newCloudFile, icon = SdIcon.Add)
    SdButton(
        text = tr("Usar una copia que ya tengo"),
        onClick = pickers.ownCloudFile,
        style = SdButtonStyle.Secondary,
        icon = SdIcon.Search,
    )
    Note(
        tr("Si tu nube no aparece, como Proton Drive, que no deja escribir a otras apps, usa «Enviar a otra app» " +
            "cuando quieras subir una copia."),
    )
}

@Composable
private fun ConnectedCloud(cloud: CloudState, vm: AppViewModel) {
    Note("${cloud.provider} · ${cloud.fileName}")
    Note(
        when {
            cloud.copying -> tr("Copiando a la nube…")
            cloud.copiedAt == 0L -> tr("Todavía no se ha hecho ninguna copia.")
            else -> tr("Última copia: {0} ({1})", formatDateTime(cloud.copiedAt), formatBytes(cloud.size))
        },
    )
    cloudErrorText(cloud)?.let { Note(it) }
    if (cloud.error == null && !cloud.verified) {
        Note(tr("{0} la ha recibido, pero no ha dejado comprobarla.", cloud.provider))
    }
    if (cloud.local) {
        Note(tr("Este archivo está en el propio dispositivo: si lo pierdes o se estropea, la copia se va con él."))
    }
    Note(
        tr("Van todas las versiones que guardaste tú y las {0} últimas automáticas de cada partida.", CloudBackup.AUTOMATIC_PER_SLOT),
    )
    SdButton(text = tr("Copiar ahora"), onClick = vm::copyToCloud, icon = SdIcon.Refresh)
    SdButton(text = tr("Desconectar"), onClick = vm::requestDisconnectCloud, style = SdButtonStyle.Secondary, icon = SdIcon.Close)
}

@Composable
private fun AdvancedSection(state: AppUiState, vm: AppViewModel) {
    Section(tr("Avanzado")) {
        SdToggle(
            checked = state.settings.advancedMode,
            onCheckedChange = { on -> vm.updateSettings { it.copy(advancedMode = on) } },
            label = tr("Modo avanzado"),
            description = tr("Editar Pokémon, ver si son legales y corregirlos."),
        )
        Note(
            tr("Los Pokémon creados o modificados pueden no ser admitidos en juegos en línea ni en intercambios. " +
                "Hazlo sabiendo lo que haces."),
        )
    }
}

@Composable
private fun StorageSection(state: AppUiState) {
    val pickers = LocalStoragePickers.current
    Section(tr("Acceso al almacenamiento")) {
        val canRequestAll = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        Note(
            when (state.storageAccess) {
                is StorageAccess.Full -> tr("Concedido: SaveDex puede leer y escribir las partidas del dispositivo.")
                is StorageAccess.Scoped -> tr("Limitado a la carpeta que elegiste.")
                StorageAccess.Unavailable -> tr("Sin acceso todavía. Puedes añadir archivos sueltos igualmente.")
            },
        )
        if (canRequestAll && state.storageAccess !is StorageAccess.Full) {
            SdButton(text = tr("Permitir acceso a los archivos"), onClick = pickers.allFiles, icon = SdIcon.Search)
        }
        SdButton(
            text = tr("Elegir carpeta"),
            onClick = pickers.folder,
            style = SdButtonStyle.Secondary,
            icon = SdIcon.Box,
        )
    }
}

@Composable
private fun TutorialSection(vm: AppViewModel) {
    Section(tr("Tutorial")) {
        Note(tr("Un recorrido por todo lo que hace SaveDex, con partidas de ejemplo. Las tuyas no se tocan."))
        SdButton(text = tr("Ver el tutorial"), onClick = vm::startTutorial, icon = SdIcon.Star)
    }
}

private const val SOURCE_URL = "https://github.com/Protinger/SaveDex"

@Composable
private fun AboutSection() {
    val context = LocalContext.current
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    Section(tr("Acerca de")) {
        Note(tr("SaveDex {0}. Software libre con licencia GPLv3.", version))
        SdButton(
            text = tr("Ver el código fuente"),
            onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE_URL))) }
            },
            style = SdButtonStyle.Secondary,
            icon = SdIcon.Right,
        )
        Note(
            tr("Privacidad: sin cuentas, anuncios ni estadísticas. Tus partidas no salen del dispositivo, salvo que " +
                "conectes tu propia nube. Lo demás que usa internet son las imágenes, y puedes apagarlas arriba."),
        )
        Note(tr("La lectura y escritura de partidas usa PKHeX.Core, de kwsch (GPLv3)."))
        Note(
            tr("Las imágenes no vienen con la app. Se descargan de PokeAPI, los proyectos pret, Pokémon Showdown, " +
                "Pokémon Database, WikiDex, PokéWiki y Serebii, y pertenecen a sus dueños."),
        )
        Note(tr("La tipografía SaveDex Pixel deriva de Press Start 2P y Fusion Pixel (licencia SIL OFL 1.1). Música y sonidos propios."))
        Note(
            tr("Herramienta no oficial. No está afiliada, respaldada ni patrocinada por Nintendo, The Pokémon Company, " +
                "Game Freak ni Creatures."),
        )
    }
}
