package com.savedex.app.display

import com.savedex.app.settings.ScreenMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplaySelectionTest {

    private fun candidate(
        id: Int,
        isValid: Boolean = true,
        isPresentation: Boolean = true,
        isPrivate: Boolean = false,
        isOff: Boolean = false,
        isOn: Boolean = true,
        kind: DisplayKind = DisplayKind.BUILT_IN,
        widthPx: Int = 1240,
        heightPx: Int = 1080,
        inPresentationCategory: Boolean = isPresentation,
    ) = DisplayCandidate(
        displayId = id,
        isValid = isValid,
        isPresentation = isPresentation,
        isPrivate = isPrivate,
        isOff = isOff,
        isOn = isOn,
        kind = kind,
        widthPx = widthPx,
        heightPx = heightPx,
        inPresentationCategory = inPresentationCategory,
    )

    @Test
    fun selectsBuiltInPresentationDisplayLikeAynThor() {
        val top = candidate(id = 0, widthPx = 1920, heightPx = 1080)
        val bottom = candidate(id = 2, widthPx = 1240, heightPx = 1080)

        val picked = selectSecondaryDisplay(hostDisplayId = 0, candidates = listOf(top, bottom))
        assertEquals(2, picked?.displayId)
    }

    @Test
    fun ignoresHostDisplayAndInvalidOrOffDisplays() {
        val candidates = listOf(
            candidate(id = 0),
            candidate(id = 1, isValid = false),
            candidate(id = 2, isOff = true, isOn = false),
            candidate(id = 3, isPresentation = false),
            candidate(id = 4, kind = DisplayKind.UNKNOWN),
        )
        assertNull(selectSecondaryDisplay(hostDisplayId = 0, candidates = candidates))
    }

    @Test
    fun ignoresTinyDisplays() {
        val tinyWidth = candidate(id = 1, widthPx = 160, heightPx = 600)
        val tinyHeight = candidate(id = 2, widthPx = 600, heightPx = 239)
        assertNull(selectSecondaryDisplay(hostDisplayId = 0, candidates = listOf(tinyWidth, tinyHeight)))

        val minOk = candidate(id = 3, widthPx = 240, heightPx = 240)
        assertEquals(3, selectSecondaryDisplay(hostDisplayId = 0, candidates = listOf(minOk))?.displayId)
    }

    @Test
    fun handlesPrivateAndVirtualDisplaysByPresentationFlag() {
        val privateNoFlag = candidate(id = 1, isPrivate = true, isPresentation = false)
        val virtualNoFlag = candidate(id = 2, kind = DisplayKind.VIRTUAL, isPresentation = false)
        assertNull(selectSecondaryDisplay(hostDisplayId = 0, candidates = listOf(privateNoFlag, virtualNoFlag)))

        val virtualWithFlag = candidate(id = 3, kind = DisplayKind.VIRTUAL, isPresentation = true)
        assertEquals(3, selectSecondaryDisplay(hostDisplayId = 0, candidates = listOf(virtualWithFlag))?.displayId)

        val privateWithFlag = candidate(id = 4, isPrivate = true, isPresentation = true, kind = DisplayKind.EXTERNAL)
        assertEquals(4, selectSecondaryDisplay(hostDisplayId = 0, candidates = listOf(privateWithFlag))?.displayId)
    }

    @Test
    fun unspecifiedKindRequiresPresentationCategory() {
        val outsideCategory = candidate(
            id = 1,
            kind = DisplayKind.UNSPECIFIED,
            isPresentation = true,
            inPresentationCategory = false,
        )
        assertNull(selectSecondaryDisplay(hostDisplayId = 0, candidates = listOf(outsideCategory)))

        val insideCategory = candidate(
            id = 2,
            kind = DisplayKind.UNSPECIFIED,
            isPresentation = true,
            inPresentationCategory = true,
        )
        assertEquals(2, selectSecondaryDisplay(hostDisplayId = 0, candidates = listOf(insideCategory))?.displayId)
    }

    @Test
    fun prefersPhysicalNonPrivateThenOnThenLargerAreaThenLowerId() {
        val virtualLarge = candidate(id = 1, kind = DisplayKind.VIRTUAL, widthPx = 3840, heightPx = 2160)
        val externalPrivate = candidate(id = 2, kind = DisplayKind.EXTERNAL, isPrivate = true, widthPx = 1920, heightPx = 1080)
        val builtInDoze = candidate(id = 3, kind = DisplayKind.BUILT_IN, isOn = false, widthPx = 1920, heightPx = 1080)
        val builtInSmall = candidate(id = 4, kind = DisplayKind.BUILT_IN, isOn = true, widthPx = 1240, heightPx = 1080)
        val builtInLargeB = candidate(id = 6, kind = DisplayKind.BUILT_IN, isOn = true, widthPx = 1920, heightPx = 1080)
        val builtInLargeA = candidate(id = 5, kind = DisplayKind.BUILT_IN, isOn = true, widthPx = 1920, heightPx = 1080)

        val picked = selectSecondaryDisplay(
            hostDisplayId = 0,
            candidates = listOf(
                virtualLarge,
                externalPrivate,
                builtInDoze,
                builtInSmall,
                builtInLargeB,
                builtInLargeA,
            ),
        )
        assertEquals(5, picked?.displayId)
    }

    @Test
    fun computeDisplayLayoutHonorsModesAndFailureFallback() {
        val autoWith = computeDisplayLayout(ScreenMode.AUTO, hasSecondaryDisplay = true)
        assertTrue(autoWith.dual)
        assertTrue(autoWith.secondaryAvailable)

        val autoWithout = computeDisplayLayout(ScreenMode.AUTO, hasSecondaryDisplay = false)
        assertFalse(autoWithout.dual)
        assertFalse(autoWithout.secondaryAvailable)

        val singleWith = computeDisplayLayout(ScreenMode.SINGLE, hasSecondaryDisplay = true)
        assertFalse(singleWith.dual)
        assertTrue(singleWith.secondaryAvailable)

        val dualWith = computeDisplayLayout(ScreenMode.DUAL, hasSecondaryDisplay = true)
        assertTrue(dualWith.dual)
        assertTrue(dualWith.secondaryAvailable)

        val dualWithout = computeDisplayLayout(ScreenMode.DUAL, hasSecondaryDisplay = false)
        assertFalse(dualWithout.dual)
        assertFalse(dualWithout.secondaryAvailable)

        val failed = computeDisplayLayout(ScreenMode.DUAL, hasSecondaryDisplay = true, presentationFailed = true)
        assertFalse(failed.dual)
        assertTrue(failed.secondaryAvailable)
    }

    private val thorTop = candidate(
        id = 0, kind = DisplayKind.UNSPECIFIED, widthPx = 1920, heightPx = 1080,
        isPresentation = false,
    )
    private val thorBottom = candidate(id = 4, kind = DisplayKind.UNSPECIFIED, widthPx = 1240, heightPx = 1080)

    private fun layoutFor(mode: ScreenMode, vararg displays: DisplayCandidate) = computeDisplayLayout(
        screenMode = mode,
        hasSecondaryDisplay = selectSecondaryDisplay(hostDisplayId = 0, candidates = displays.toList()) != null,
    )

    @Test
    fun singleScreenDeviceNeverGoesDual() {
        ScreenMode.entries.forEach { mode -> assertFalse(layoutFor(mode, thorTop).dual) }
    }

    @Test
    fun aynThorGoesDualUnlessForcedSingle() {
        assertTrue(layoutFor(ScreenMode.AUTO, thorTop, thorBottom).dual)
        assertTrue(layoutFor(ScreenMode.DUAL, thorTop, thorBottom).dual)
        assertFalse(layoutFor(ScreenMode.SINGLE, thorTop, thorBottom).dual)
    }

    @Test
    fun switchedOffSecondScreenFallsBackToSingle() {
        val off = thorBottom.copy(isOff = true, isOn = false)
        assertFalse(layoutFor(ScreenMode.AUTO, thorTop, off).dual)
        assertFalse(layoutFor(ScreenMode.DUAL, thorTop, off).secondaryAvailable)
    }

    @Test
    fun removingTheSecondScreenFallsBackToSingle() {
        assertTrue(layoutFor(ScreenMode.AUTO, thorTop, thorBottom).dual)
        assertFalse(layoutFor(ScreenMode.AUTO, thorTop).dual)
    }
}
