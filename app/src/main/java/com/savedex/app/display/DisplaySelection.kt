package com.savedex.app.display

import com.savedex.app.settings.ScreenMode

data class DisplayLayout(
    val dual: Boolean,
    val secondaryAvailable: Boolean,
)

enum class DisplayKind {
    BUILT_IN,
    EXTERNAL,
    WIFI,
    OVERLAY,
    VIRTUAL,
    /** Display type is not exposed via public SDK APIs; rely on DISPLAY_CATEGORY_PRESENTATION. */
    UNSPECIFIED,
    UNKNOWN,
}

data class DisplayCandidate(
    val displayId: Int,
    val isValid: Boolean,
    val isPresentation: Boolean,
    val isPrivate: Boolean,
    val isOff: Boolean,
    val isOn: Boolean,
    val kind: DisplayKind,
    val widthPx: Int,
    val heightPx: Int,
    val inPresentationCategory: Boolean = isPresentation,
)

const val MIN_SECONDARY_DISPLAY_SIDE_PX = 240

/**
 * Pure display-selection logic for dual-screen presentation hosts.
 *
 * A candidate must:
 * - differ from [hostDisplayId]
 * - be valid and not OFF
 * - carry FLAG_PRESENTATION
 * - be at least [MIN_SECONDARY_DISPLAY_SIDE_PX] on both sides
 * - have a content-suited type (private/virtual/overlay displays are ignored unless
 *   explicitly marked with FLAG_PRESENTATION; UNSPECIFIED requires
 *   DISPLAY_CATEGORY_PRESENTATION; UNKNOWN is always ignored)
 */
fun selectSecondaryDisplay(
    hostDisplayId: Int,
    candidates: List<DisplayCandidate>,
): DisplayCandidate? {
    val eligible = candidates.filter { candidate ->
        if (candidate.displayId == hostDisplayId) return@filter false
        if (!candidate.isValid || candidate.isOff) return@filter false
        if (!candidate.isPresentation) return@filter false
        if (candidate.widthPx < MIN_SECONDARY_DISPLAY_SIDE_PX ||
            candidate.heightPx < MIN_SECONDARY_DISPLAY_SIDE_PX
        ) {
            return@filter false
        }
        when (candidate.kind) {
            DisplayKind.BUILT_IN,
            DisplayKind.EXTERNAL,
            DisplayKind.WIFI,
            -> true
            DisplayKind.VIRTUAL,
            DisplayKind.OVERLAY,
            -> candidate.isPresentation
            DisplayKind.UNSPECIFIED -> candidate.inPresentationCategory
            DisplayKind.UNKNOWN -> false
        }
    }

    return eligible.minWithOrNull(
        compareByDescending<DisplayCandidate> { !it.isPrivate && it.kind.isPhysical }
            .thenByDescending { !it.isPrivate && it.inPresentationCategory }
            .thenByDescending { it.isOn }
            .thenByDescending { it.widthPx.toLong() * it.heightPx.toLong() }
            .thenBy { it.displayId },
    )
}

fun computeDisplayLayout(
    screenMode: ScreenMode,
    hasSecondaryDisplay: Boolean,
    presentationFailed: Boolean = false,
): DisplayLayout {
    val canShowDual = hasSecondaryDisplay && !presentationFailed
    val dual = when (screenMode) {
        ScreenMode.AUTO -> canShowDual
        ScreenMode.SINGLE -> false
        ScreenMode.DUAL -> canShowDual
    }
    return DisplayLayout(
        dual = dual,
        secondaryAvailable = hasSecondaryDisplay,
    )
}

private val DisplayKind.isPhysical: Boolean
    get() = this == DisplayKind.BUILT_IN ||
        this == DisplayKind.EXTERNAL ||
        this == DisplayKind.WIFI
