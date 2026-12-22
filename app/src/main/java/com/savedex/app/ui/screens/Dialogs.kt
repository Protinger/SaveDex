package com.savedex.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.savedex.app.AppDialog
import com.savedex.app.AppUiState
import com.savedex.app.QuickActionItem
import com.savedex.app.AppViewModel
import com.savedex.app.ui.components.SdButton
import com.savedex.app.ui.components.SdButtonStyle
import com.savedex.app.ui.components.SdDialog
import com.savedex.app.ui.components.SdIcon
import com.savedex.app.ui.components.SdTextField
import com.savedex.app.ui.components.SdToggle
import com.savedex.app.ui.components.glassCell
import com.savedex.app.ui.components.sdClickable
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.core.domain.slotLabel
import com.savedex.core.domain.tr

private const val MAX_NAME_LENGTH = 40

/** Every [AppDialog], drawn inside the interactive window. */
@Composable
internal fun AppDialogs(state: AppUiState, vm: AppViewModel) {
    val dialog = state.dialog ?: return
    // Keyed so that replacing one dialog with another starts it fresh, focus included.
    key(dialog) {
        when (dialog) {
            is AppDialog.Error -> MessageDialog(dialog.title, dialog.message, vm)
            is AppDialog.Info -> MessageDialog(dialog.title, dialog.message, vm)
            is AppDialog.Confirm -> SdDialog(dialog.title, vm::dismissDialog) {
                Body(dialog.message)
                Buttons(
                    confirm = dialog.confirmLabel,
                    style = if (dialog.destructive) SdButtonStyle.Danger else SdButtonStyle.Primary,
                    onCancel = vm::dismissDialog,
                    onConfirm = dialog.onConfirm,
                )
            }
            is AppDialog.EmulatorCloseWarning -> SdDialog(
                tr("Cierra el emulador antes de modificar la partida"),
                vm::dismissDialog,
            ) {
                Body(
                    tr("Si el juego sigue abierto en el emulador, puede sobrescribir los cambios al guardar. " +
                        "SaveDex hace una copia antes de escribir, pero cierra el emulador primero."),
                )
                Buttons(
                    confirm = tr("Ya está cerrado"),
                    onCancel = vm::dismissDialog,
                    onConfirm = dialog.onContinue,
                )
            }
            is AppDialog.CreateSlot -> CreateSlotDialog(dialog.gameId, vm)
            is AppDialog.NewPlaySlot -> RenameDialog(
                tr("Nueva partida"),
                tr("Nombre de la partida"),
                dialog.suggestedName,
                vm,
                confirmLabel = tr("Jugar"),
            ) { vm.confirmNewPlaySlot(dialog.gameId, it) }
            is AppDialog.RenameSlot -> RenameDialog(tr("Cambiar nombre"), tr("Nombre de la partida"), slotLabel(dialog.slot.name), vm) {
                vm.confirmRenameSlot(dialog.slot, it)
            }
            is AppDialog.RenameBox -> RenameDialog(tr("Renombrar caja"), tr("Nombre de la caja"), dialog.currentName, vm) {
                vm.confirmRenameBox(dialog.gameId, dialog.boxIndex, it)
            }
            is AppDialog.DeleteGame -> SdDialog(tr("¿Quitar {0}?", dialog.game.title), vm::dismissDialog) {
                Body(
                    tr("SaveDex olvidará este juego, sus partidas y sus copias guardadas. " +
                        "El archivo del emulador no se toca."),
                )
                Buttons(
                    confirm = tr("Quitar"),
                    style = SdButtonStyle.Danger,
                    onCancel = vm::dismissDialog,
                    onConfirm = { vm.confirmDeleteGame(dialog.game) },
                )
            }
            is AppDialog.WithdrawToGame -> SdDialog(tr("¿A qué partida?"), vm::dismissDialog) {
                Body(tr("{0} irá al primer hueco libre de las cajas.", dialog.entry.info.displayName()))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.games.forEach { game ->
                        SdButton(
                            text = state.nameOf(game),
                            onClick = { vm.withdrawToFirstFree(dialog.entry, game) },
                            modifier = Modifier.fillMaxWidth(),
                            style = SdButtonStyle.Secondary,
                            icon = SdIcon.Save,
                        )
                    }
                }
            }
            is AppDialog.QuickActions -> SdDialog(dialog.title, vm::dismissDialog) {
                QuickActionList(dialog.actions)
            }
            AppDialog.TutorialWelcome -> SdDialog(tr("Te damos la bienvenida"), onDismiss = {}, dismissible = false) {
                Body(
                    tr("SaveDex reúne tus partidas de Pokémon: guarda copias, mueve Pokémon entre juegos y abre el " +
                        "emulador donde lo dejaste.\n\n¿Hacemos un recorrido de unos minutos? Usa dos partidas de " +
                        "ejemplo que se borran al terminar."),
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SdButton(tr("Empezar el tutorial"), vm::startTutorial, Modifier.fillMaxWidth(), icon = SdIcon.Play)
                    SdButton(tr("Ahora no"), vm::declineTutorial, Modifier.fillMaxWidth(), style = SdButtonStyle.Secondary)
                }
            }
            AppDialog.ClearCacheConfirm -> SdDialog(tr("¿Borrar los iconos?"), vm::dismissDialog) {
                Body(tr("Se volverán a descargar cuando hagan falta, si las imágenes en línea están activadas."))
                Buttons(
                    confirm = tr("Borrar"),
                    style = SdButtonStyle.Danger,
                    onCancel = vm::dismissDialog,
                    onConfirm = vm::confirmClearSpriteCache,
                )
            }
        }
    }
}

/** Short lists stay in one column; longer ones take two, if there is width for them, to fit in the window's height. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickActionList(actions: List<QuickActionItem>) {
    BoxWithConstraints {
        val columns = if (actions.size > 4 && maxWidth >= TwoColumnsWidth) 2 else 1
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = columns,
        ) {
            actions.forEach { action ->
                ActionRow(
                    label = action.label,
                    destructive = action.destructive,
                    onClick = action.onSelect,
                    modifier = Modifier.weight(1f),
                )
            }
            // An odd count leaves the last row with one item that would stretch across; keep its width equal.
            if (columns == 2 && actions.size % 2 == 1) Box(Modifier.weight(1f))
        }
    }
}

private val TwoColumnsWidth = 360.dp

/** A glass row whose label wraps to two lines instead of being cut. */
@Composable
private fun ActionRow(label: String, destructive: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .sdClickable(onClick = onClick)
            .glassCell(cornerRadius = 18.dp, selected = false)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (destructive) SaveDexColors.DangerDeep else SaveDexColors.Ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MessageDialog(title: String, message: String, vm: AppViewModel) {
    SdDialog(title, vm::dismissDialog) {
        Body(message)
        SdButton(text = tr("Entendido"), onClick = vm::dismissDialog, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Body(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = SaveDexColors.Ink,
        modifier = Modifier.padding(bottom = 16.dp),
    )
}

@Composable
private fun Buttons(
    confirm: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    style: SdButtonStyle = SdButtonStyle.Primary,
    enabled: Boolean = true,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SdButton(
            text = tr("Cancelar"),
            onClick = onCancel,
            modifier = Modifier.weight(1f),
            style = SdButtonStyle.Secondary,
        )
        SdButton(
            text = confirm,
            onClick = onConfirm,
            modifier = Modifier.weight(1.4f),
            style = style,
            enabled = enabled,
        )
    }
}

@Composable
private fun CreateSlotDialog(gameId: String, vm: AppViewModel) {
    var name by rememberSaveable { mutableStateOf("") }
    var copyCurrent by rememberSaveable { mutableStateOf(true) }
    SdDialog(tr("Nueva partida"), vm::dismissDialog) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SdTextField(
                value = name,
                onValueChange = { name = it.take(MAX_NAME_LENGTH) },
                label = tr("Nombre (por ejemplo, Reto o Segunda vuelta)"),
            )
            SdToggle(
                checked = copyCurrent,
                onCheckedChange = { copyCurrent = it },
                label = tr("Empezar con la partida actual"),
                description = tr("Sin copia es una partida nueva: al activarla, el juego empieza desde cero."),
            )
            Buttons(
                confirm = tr("Crear"),
                enabled = name.isNotBlank(),
                onCancel = vm::dismissDialog,
                onConfirm = { vm.confirmCreateSlot(gameId, name, copyCurrent) },
            )
        }
    }
}

@Composable
private fun RenameDialog(
    title: String,
    label: String,
    current: String,
    vm: AppViewModel,
    confirmLabel: String = tr("Guardar"),
    onSave: (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(current) }
    SdDialog(title, vm::dismissDialog) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SdTextField(value = name, onValueChange = { name = it.take(MAX_NAME_LENGTH) }, label = label)
            Buttons(
                confirm = confirmLabel,
                enabled = name.isNotBlank(),
                onCancel = vm::dismissDialog,
                onConfirm = { onSave(name) },
            )
        }
    }
}
