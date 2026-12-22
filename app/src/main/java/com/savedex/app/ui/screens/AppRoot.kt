package com.savedex.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savedex.app.AppRoute
import com.savedex.app.AppUiState
import com.savedex.app.AppViewModel
import com.savedex.app.GameTab
import com.savedex.app.audio.LocalSoundPlayer
import com.savedex.app.audio.Sfx
import com.savedex.app.audio.SoundPlayer
import com.savedex.app.display.DisplayLayout
import com.savedex.app.display.DualScreenHost
import com.savedex.app.i18n.AppLanguage
import com.savedex.app.i18n.Languages
import com.savedex.app.settings.AppSettings
import com.savedex.app.sprites.LocalSpriteRepository
import com.savedex.app.sprites.SpriteRepository
import com.savedex.app.tutorial.LocalTutorialTarget
import com.savedex.app.tutorial.TutorialBar
import com.savedex.app.tutorial.TutorialCard
import com.savedex.app.ui.background.BackdropCover
import com.savedex.app.ui.background.LivingBackground
import com.savedex.app.ui.background.LocalBackdropCover
import com.savedex.app.ui.components.GlassDefaults
import com.savedex.app.ui.components.GlassRoot
import com.savedex.app.ui.components.GlassTint
import com.savedex.app.ui.components.SdIcon
import com.savedex.app.ui.components.SdIconButton
import com.savedex.app.ui.components.SdIconImage
import com.savedex.app.ui.components.SdLoading
import com.savedex.app.ui.components.SdPanel
import com.savedex.app.ui.components.glass
import com.savedex.app.ui.components.glassContentColor
import com.savedex.app.ui.components.keyboardOpen
import com.savedex.app.ui.components.scrim
import com.savedex.app.ui.components.sdClickable
import com.savedex.app.ui.components.usingGamepad
import com.savedex.app.ui.screens.advanced.AdvancedScreen
import com.savedex.app.ui.screens.pokedex.PokedexScreen
import com.savedex.app.ui.screens.pokedex.PokedexStage
import com.savedex.app.ui.theme.LocalReduceMotion
import com.savedex.app.ui.theme.ProvideAmbientClock
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.app.ui.theme.SaveDexTheme
import com.savedex.core.domain.tr
import kotlinx.coroutines.delay

/** System pickers live in the activity window: the second screen has no activity result registry. */
internal class StoragePickers(
    val allFiles: () -> Unit,
    val folder: () -> Unit,
    val saveFile: () -> Unit,
    val romFile: () -> Unit = {},
    val exportZip: () -> Unit = {},
    val importZip: () -> Unit = {},
    val newCloudFile: () -> Unit = {},
    val ownCloudFile: () -> Unit = {},
)

internal val LocalStoragePickers = staticCompositionLocalOf { StoragePickers({}, {}, {}) }

@Composable
fun AppRoot(
    vm: AppViewModel,
    soundPlayer: SoundPlayer,
    sprites: SpriteRepository,
    onExit: () -> Unit,
) {
    val holder = vm.uiState.collectAsState()
    val state by holder
    val badgePanel = remember { BadgePanelState() }
    val settingsScroll = remember(state.currentRoute == AppRoute.Settings) { ScrollState(0) }
    val keys = remember(vm, badgePanel) { KeyRouter(vm, badgePanel) }

    // Composed first, so dialogs and screens that handle Back themselves take priority.
    BackHandler {
        when {
            state.currentRoute == AppRoute.Home && state.dialog == null && badgePanel.openGameId != null -> badgePanel.close()
            !vm.onActionB() -> vm.requestExit(onExit)
        }
    }

    SoundEffects(state, soundPlayer)
    val pickers = rememberStoragePickers(vm)

    val activityContext = LocalContext.current

    // Provided above the display host so both windows inherit them.
    CompositionLocalProvider(
        LocalStoragePickers provides pickers,
        LocalSoundPlayer provides soundPlayer,
        LocalSpriteRepository provides sprites,
        LocalBadgePanel provides badgePanel,
        LocalSettingsScroll provides settingsScroll,
    ) {
        DualScreenHost(
            settings = state.settings,
            primary = { layout ->
                WindowFrame(holder.value.settings, activityContext) {
                    val latest = holder.value
                    when {
                        !latest.bootDone -> BootScreen(onFinished = vm::finishBoot)
                        layout.dual -> StageWithGuide(latest, vm, layout)
                        else -> Deck(latest, vm, layout)
                    }
                }
            },
            secondary = { layout ->
                WindowFrame(holder.value.settings, activityContext) {
                    val latest = holder.value
                    if (!latest.bootDone) BootScreen(onFinished = vm::finishBoot) else Deck(latest, vm, layout)
                }
            },
            onKeyEvent = keys::handle,
        )
    }
}

@Composable
private fun WindowFrame(settings: AppSettings, activityContext: Context, content: @Composable () -> Unit) {
    val language by Languages.current.collectAsState()
    val cover = remember { BackdropCover() }
    SaveDexTheme(if (language == AppLanguage.CHINESE) "zh-Hans" else language.tag) {
        CompositionLocalProvider(
            LocalBackdropCover provides cover,
            LocalReduceMotion provides settings.reduceMotion,
            // hiltViewModel() needs a context that leads to the activity; the second screen's window has none.
            // Density and configuration stay those of the window.
            LocalContext provides activityContext,
        ) {
            WithCompactKeyboard {
                ProvideAmbientClock {
                    GlassRoot(
                        background = { LivingBackground(Modifier.fillMaxSize(), reduceMotion = settings.reduceMotion) },
                        modifier = Modifier.fillMaxSize(),
                        // Texts are plain strings: a new language means composing the screens again.
                        content = { key(language) { content() } },
                    )
                }
            }
        }
    }
}

/** In landscape the system keyboard covers the whole window with its own text box unless told not to. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun WithCompactKeyboard(content: @Composable () -> Unit) {
    val interceptor = remember {
        PlatformTextInputInterceptor { request, nextHandler ->
            nextHandler.startInputMethod(
                PlatformTextInputMethodRequest { info ->
                    val connection = request.createInputConnection(info)
                    info.imeOptions = info.imeOptions or
                        EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_FLAG_NO_EXTRACT_UI
                    connection
                },
            )
        }
    }
    InterceptPlatformTextInput(interceptor, content)
}

@Composable
private fun SoundEffects(state: AppUiState, soundPlayer: SoundPlayer) {
    LaunchedEffect(state.settings.sfxVolume, state.settings.musicVolume) {
        soundPlayer.setVolumes(state.settings.sfxVolume, state.settings.musicVolume)
    }

    LaunchedEffect(state.bootDone) { soundPlayer.music(state.bootDone) }

    LaunchedEffect(Unit) {
        if (!state.bootDone) {
            // Effects load asynchronously; give the pool a moment on a cold start.
            delay(BOOT_SOUND_DELAY_MILLIS)
            soundPlayer.play(Sfx.Boot)
        }
    }

    // Events that already happened before this composition are not replayed.
    val played = remember { longArrayOf(state.sfxEvent?.first ?: 0L, state.sparkleEventId) }
    val event = state.sfxEvent
    LaunchedEffect(event?.first) {
        if (event != null && event.first != played[0]) {
            played[0] = event.first
            // Dialogs play their own opening sound.
            if (event.second != Sfx.Open || state.dialog == null) soundPlayer.play(event.second)
        }
    }
    LaunchedEffect(state.sparkleEventId) {
        if (state.sparkleEventId != played[1]) {
            played[1] = state.sparkleEventId
            soundPlayer.play(Sfx.Sparkle)
        }
    }
}

@Composable
private fun rememberStoragePickers(vm: AppViewModel): StoragePickers {
    fun ActivityResult.pickedUri(): Uri? = data?.data?.takeIf { resultCode == Activity.RESULT_OK }

    val allFiles = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.refreshStorageAccess()
        vm.reloadCurrentContent()
    }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.pickedUri()?.let(vm::onDocumentTreeGranted)
    }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.pickedUri()?.let(vm::importManualFile)
    }
    val romFile = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        vm.onRomPicked(result.pickedUri())
    }
    val exportZip = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.pickedUri()?.let(vm::exportLibrary)
    }
    val importZip = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.pickedUri()?.let(vm::reviewImport)
    }
    val cloudFile = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.pickedUri()?.let(vm::connectCloud)
    }
    // The ROM of a game was not found next to its save: ask for it once.
    val romRequest = vm.uiState.collectAsState().value.romPick
    LaunchedEffect(romRequest?.seq) {
        if (romRequest != null) {
            vm.takeRomPick()
            runCatching { romFile.launch(vm.createRomPickIntent()) }
        }
    }
    return remember(vm, allFiles, folder, saveFile) {
        StoragePickers(
            allFiles = {
                runCatching { allFiles.launch(vm.createManageAllFilesIntent()) }.onFailure {
                    // Some builds lack the per-app screen; fall back to the list, then to picking a folder.
                    runCatching { allFiles.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                        .onFailure { runCatching { folder.launch(vm.createOpenDocumentTreeIntent()) } }
                }
            },
            folder = { runCatching { folder.launch(vm.createOpenDocumentTreeIntent()) } },
            saveFile = { runCatching { saveFile.launch(vm.createManualSavePickerIntent()) } },
            exportZip = { runCatching { exportZip.launch(vm.createZipIntent()) } },
            importZip = { runCatching { importZip.launch(vm.openZipIntent()) } },
            newCloudFile = { runCatching { cloudFile.launch(vm.createCloudFileIntent()) } },
            ownCloudFile = { runCatching { cloudFile.launch(vm.openZipIntent()) } },
        )
    }
}

/** The gamepad always drives the other window, so nothing here may show a second focus ring. */
@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.touchOnly(): Modifier = focusProperties { enter = { FocusRequester.Cancel } }.focusGroup()

// ---- Interactive window ----

/** The showcase screen, with the explanations of the tour below it while it runs. */
@Composable
private fun StageWithGuide(state: AppUiState, vm: AppViewModel, layout: DisplayLayout) {
    Column(Modifier.fillMaxSize().touchOnly(), horizontalAlignment = Alignment.CenterHorizontally) {
        val stage = Modifier.fillMaxWidth().weight(1f)
        if (state.pokedex != null) PokedexStage(state, stage) else StagePane(state, vm, layout, stage)
        state.tutorial?.let { TutorialCard(it.step, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) }
    }
}

/** The window the user drives: the current screen plus every overlay. */
@Composable
private fun Deck(state: AppUiState, vm: AppViewModel, layout: DisplayLayout) {
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalTutorialTarget provides state.tutorial?.step?.target) {
                DeckScreen(state, vm, layout, Modifier.fillMaxWidth().weight(1f))
            }
            state.tutorial?.takeUnless { keyboardOpen() }?.let { tutorial ->
                TutorialBar(
                    step = tutorial.step,
                    explain = !layout.dual,
                    onNext = { vm.onTutorialNext() },
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                )
            }
        }
        state.busyMessage?.let { BusyOverlay(it) }
        AppDialogs(state, vm)
    }
}

@Composable
private fun DeckScreen(state: AppUiState, vm: AppViewModel, layout: DisplayLayout, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val wide = maxWidth > maxHeight && maxWidth >= SidePanelMinWidth
        val route = state.currentRoute
        val showsDetail = !layout.dual && when (route) {
            is AppRoute.GameDetail -> state.gameScreen.tab != GameTab.SLOTS
            AppRoute.Bank -> true
            else -> false
        }

        when {
            showsDetail && wide -> Row(Modifier.fillMaxSize()) {
                RouteContent(state, vm, layout, Modifier.weight(1f).fillMaxHeight())
                SideDetail(state, vm, Modifier.width(SidePanelWidth).fillMaxHeight().padding(8.dp))
            }
            showsDetail -> Column(Modifier.fillMaxSize()) {
                RouteContent(state, vm, layout, Modifier.weight(1f).fillMaxWidth())
                SelectedBar(state, vm, Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp))
            }
            else -> RouteContent(state, vm, layout, Modifier.fillMaxSize())
        }

        if (state.detailSheetOpen && state.selectedPokemon != null) {
            DetailSheet(state, vm, wide = maxWidth >= SheetWideWidth)
        }
        PlayPickerOverlay(state, vm)
        // Clear of the hint line at the bottom of the library.
        Toast(state.toast, Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp))
    }
}

@Composable
private fun RouteContent(state: AppUiState, vm: AppViewModel, layout: DisplayLayout, modifier: Modifier) {
    val route = state.currentRoute
    val reduceMotion = LocalReduceMotion.current
    key(route) {
        val enter = remember { Animatable(if (reduceMotion) 1f else 0f) }
        LaunchedEffect(Unit) {
            enter.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow))
        }
        Box(
            modifier.graphicsLayer {
                alpha = enter.value.coerceIn(0f, 1f)
                translationY = (1f - enter.value) * 24.dp.toPx()
            },
        ) {
            val fill = Modifier.fillMaxSize()
            when (route) {
                AppRoute.Home ->
                    if (state.pokedex != null) PokedexScreen(state, vm, layout, fill) else HomeScreen(state, vm, fill)
                AppRoute.AddGame -> AddGameScreen(state, vm, fill)
                is AppRoute.GameDetail -> GameScreen(state, vm, layout.dual, fill)
                AppRoute.Bank -> BankScreen(state, vm, fill)
                AppRoute.Transfer -> TransferScreen(state, vm, fill)
                is AppRoute.Create -> AdvancedScreen(state, vm, fill)
                AppRoute.Settings -> SettingsScreen(state, vm, layout, fill)
            }
        }
    }
}

@Composable
private fun SideDetail(state: AppUiState, vm: AppViewModel, modifier: Modifier) {
    val selected = state.selectedPokemon
    if (selected != null) {
        Box(modifier) {
            PokemonDetail(selected, state, vm, wide = false, modifier = Modifier.fillMaxSize())
        }
    } else {
        Box(modifier, contentAlignment = Alignment.Center) {
            SdPanel(Modifier.fillMaxWidth()) {
                Text(
                    text = tr("Elige un Pokémon para ver su ficha."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SaveDexColors.Ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun SelectedBar(state: AppUiState, vm: AppViewModel, modifier: Modifier) {
    val selected = state.selectedPokemon
    if (selected == null) {
        // Keeps the bar's room: a grid that grows would put another slot under the finger.
        val onBox = state.currentRoute is AppRoute.GameDetail && state.gameScreen.tab == GameTab.BOXES
        Box(
            modifier = modifier
                .glass(cornerRadius = GlassDefaults.CardCorner, tint = GlassTint.Regular)
                .heightIn(min = 64.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (onBox) tr("Hueco vacío. Tócalo otra vez para ver las opciones.") else tr("Elige un Pokémon para ver su ficha."),
                style = MaterialTheme.typography.bodySmall,
                color = SaveDexColors.Ink,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    val info = selected.info
    Row(
        modifier = modifier
            .sdClickable(sound = Sfx.Open) { vm.openDetailSheet() }
            .glass(cornerRadius = GlassDefaults.CardCorner, tint = GlassTint.Regular)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CreatureSprite(info, Modifier.size(48.dp), gameCode = state.gameCodeOf(selected.sourceGameId))
        Column(Modifier.weight(1f)) {
            Text(
                text = info.displayName(),
                style = MaterialTheme.typography.titleMedium,
                color = SaveDexColors.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (info.egg) selected.originLabel else tr("Nv. {0} · {1}", info.level, selected.originLabel),
                style = MaterialTheme.typography.bodySmall,
                color = SaveDexColors.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        SdIconImage(SdIcon.Right, Modifier.size(20.dp), tint = SaveDexColors.Ink)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DetailSheet(state: AppUiState, vm: AppViewModel, wide: Boolean) {
    val selected = state.selectedPokemon ?: return
    val close = remember { FocusRequester() }
    LaunchedEffect(usingGamepad()) { runCatching { close.requestFocus() } }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .scrim(SaveDexColors.ShadowTint.copy(alpha = 0.62f))
                .pointerInput(Unit) { detectTapGestures { vm.closeDetailSheet() } },
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
                .padding(8.dp)
                .pointerInput(Unit) { detectTapGestures() }
                .focusProperties { exit = { FocusRequester.Cancel } }
                .focusGroup(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SdIconButton(
                icon = SdIcon.Close,
                contentDescription = tr("Cerrar ficha"),
                onClick = vm::closeDetailSheet,
                modifier = Modifier.align(Alignment.End).focusRequester(close),
            )
            PokemonDetail(selected, state, vm, wide = wide, modifier = Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun Toast(message: String?, modifier: Modifier) {
    val reduceMotion = LocalReduceMotion.current
    val last = remember { mutableStateOf("") }
    if (message != null) last.value = message
    AnimatedVisibility(
        visible = message != null,
        modifier = modifier,
        enter = if (reduceMotion) fadeIn() else fadeIn() + slideInVertically { it / 2 },
        exit = if (reduceMotion) fadeOut() else fadeOut() + slideOutVertically { it / 2 },
    ) {
        Text(
            text = last.value,
            style = MaterialTheme.typography.titleSmall,
            color = glassContentColor(GlassTint.Thick),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 460.dp)
                .glass(cornerRadius = GlassDefaults.CardCorner, tint = GlassTint.Thick)
                .padding(horizontal = 22.dp, vertical = 14.dp),
        )
    }
}

@Composable
private fun BusyOverlay(message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .scrim(SaveDexColors.ShadowTint.copy(alpha = 0.55f))
            .pointerInput(Unit) { detectTapGestures() },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SdLoading(text = message)
            Spacer(Modifier.size(8.dp))
        }
    }
}

// ---- Gamepad ----

/**
 * Shoulder and face buttons, acted on when pressed. A and B are left to the display host: it turns A into a
 * click on the focused element and B into a back press, which the innermost back handler receives.
 */
private class KeyRouter(private val vm: AppViewModel, private val badgePanel: BadgePanelState) {
    /** Keys whose press we took, so their release is taken too. */
    private val consumed = mutableSetOf<Int>()

    fun handle(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (event.action == KeyEvent.ACTION_UP) return consumed.remove(code)
        if (event.action != KeyEvent.ACTION_DOWN) return false

        if (event.repeatCount > 0) {
            if (code !in consumed) return false
            if (code == KeyEvent.KEYCODE_BUTTON_L1) vm.prevBox()
            if (code == KeyEvent.KEYCODE_BUTTON_R1) vm.nextBox()
            return true
        }

        val state = vm.uiState.value
        val handled = when {
            !state.bootDone -> (code in GameKeys).also { if (it) vm.finishBoot() }
            state.busyMessage != null -> code in GameKeys
            code == KeyEvent.KEYCODE_BUTTON_START && state.tutorial != null -> vm.onTutorialNext()
            // The play picker drives itself from its state, so it never depends on where focus happens to be.
            state.playPicker != null && state.dialog == null -> handlePicker(code, state.playPicker.focusedIndex)
            else -> when (code) {
                KeyEvent.KEYCODE_BUTTON_X -> vm.onActionX()
                KeyEvent.KEYCODE_BUTTON_Y -> vm.onActionY()
                KeyEvent.KEYCODE_BUTTON_L1 -> vm.prevBox()
                KeyEvent.KEYCODE_BUTTON_R1 -> vm.nextBox()
                KeyEvent.KEYCODE_BUTTON_SELECT -> toggleBadges(state)
                else -> false
            }
        }
        if (handled) consumed.add(code) else consumed.remove(code)
        return handled
    }

    private fun handlePicker(code: Int, focused: Int): Boolean = when (code) {
        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
            vm.choosePlayPickerIndex(focused)
            true
        }
        KeyEvent.KEYCODE_DPAD_LEFT -> true.also { vm.focusPlayPicker(focused - 1) }
        KeyEvent.KEYCODE_DPAD_RIGHT -> true.also { vm.focusPlayPicker(focused + 1) }
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> true
        KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> vm.onActionB()
        else -> code in GameKeys
    }

    /** Select opens or closes the badge panel of the highlighted library card. */
    private fun toggleBadges(state: AppUiState): Boolean {
        if (state.currentRoute != AppRoute.Home || state.dialog != null || state.pokedex != null) return false
        val id = state.highlightedGameId ?: return false
        if (state.gameSummaries[id]?.contents?.badges.isNullOrEmpty()) return false
        badgePanel.toggle(id)
        return true
    }

    private companion object {
        val GameKeys = setOf(
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_X,
            KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_L1,
            KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_START,
            KeyEvent.KEYCODE_BUTTON_SELECT,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_BACK,
        )
    }
}

private val SidePanelMinWidth = 700.dp
private val SidePanelWidth = 296.dp
private val SheetWideWidth = 600.dp
private const val BOOT_SOUND_DELAY_MILLIS = 300L
