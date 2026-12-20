package com.savedex.app.advanced

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.savedex.app.AppRoute
import com.savedex.app.AppUiState
import com.savedex.core.domain.SlotRef

/**
 * Drives the automatic legality state of [AdvancedViewModel] from the app state. Compose it once inside the
 * game screen (it draws nothing); then read [AdvancedViewModel.boxLegality] and [AdvancedViewModel.autoCheck].
 */
@Composable
fun AdvancedLegalityEffects(state: AppUiState, advanced: AdvancedViewModel = hiltViewModel()) {
    val screen = state.gameScreen
    val onGame = state.currentRoute is AppRoute.GameDetail
    val enabled = state.settings.advancedMode && onGame && screen.contents != null
    val box = screen.contents?.boxes?.getOrNull(screen.boxIndex)?.index ?: SlotRef.PARTY
    LaunchedEffect(enabled, screen.gameId, screen.contentsRevision, box) {
        advanced.trackBoxLegality(screen.gameId, box, screen.contentsRevision, enabled)
    }

    val selected = state.selectedPokemon?.takeIf { it.sourceGameId == screen.gameId }
    val slot = selected?.slotRef
    LaunchedEffect(enabled, screen.gameId, screen.contentsRevision, slot, selected?.info) {
        advanced.trackSelectedLegality(screen.gameId, slot, screen.contentsRevision, enabled)
    }
}
