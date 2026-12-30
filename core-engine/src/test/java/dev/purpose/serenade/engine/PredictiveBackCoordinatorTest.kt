package dev.purpose.serenade.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PredictiveBackCoordinatorTest {

    @Test
    fun `prioritizes overlays over webview history and exit`() {
        val all = BackNavigationSnapshot(
            isPickerActive = true,
            isFindBarOpen = true,
            isSheetOpen = true,
            isTabSwitcherOpen = true,
            canWebViewGoBack = true,
        )
        assertEquals(BackTarget.EXIT_ELEMENT_PICKER, PredictiveBackCoordinator.resolve(all))
        assertEquals(BackTarget.CLOSE_FIND_BAR, PredictiveBackCoordinator.resolve(all.copy(isPickerActive = false)))
        assertEquals(BackTarget.CLOSE_ACTIVE_SHEET, PredictiveBackCoordinator.resolve(all.copy(isPickerActive = false, isFindBarOpen = false)))
        assertEquals(
            BackTarget.CLOSE_TAB_SWITCHER,
            PredictiveBackCoordinator.resolve(all.copy(isPickerActive = false, isFindBarOpen = false, isSheetOpen = false)),
        )
        assertEquals(
            BackTarget.WEBVIEW_GO_BACK,
            PredictiveBackCoordinator.resolve(BackNavigationSnapshot(canWebViewGoBack = true)),
        )
        assertFalse(PredictiveBackCoordinator.shouldShowExitPreview(BackNavigationSnapshot(canWebViewGoBack = true)))
        assertTrue(PredictiveBackCoordinator.shouldShowExitPreview(BackNavigationSnapshot()))
    }
}
