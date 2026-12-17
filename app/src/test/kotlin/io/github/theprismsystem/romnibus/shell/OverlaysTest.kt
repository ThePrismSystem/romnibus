package io.github.theprismsystem.romnibus.shell

import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.jobs.JobState
import io.github.theprismsystem.romnibus.core.view.ButtonLayout
import io.github.theprismsystem.romnibus.core.view.Hint
import io.github.theprismsystem.romnibus.core.view.HintAction
import io.github.theprismsystem.romnibus.core.view.InputArea
import io.github.theprismsystem.romnibus.core.view.JobLine
import io.github.theprismsystem.romnibus.core.view.LibraryScreen
import io.github.theprismsystem.romnibus.core.view.PadButton
import io.github.theprismsystem.romnibus.core.view.ScreenMode
import io.github.theprismsystem.romnibus.core.view.ViewState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OverlaysTest {
    private val libraryHints = listOf(Hint(PadButton.START, HintAction.SCAN, primary = true))
    private val screen =
        LibraryScreen(
            ViewState(),
            emptyList(),
            null,
            emptyList(),
            null,
            InputArea.TABLE,
            libraryHints,
            emptyList(),
            emptyMap(),
            true,
        )

    @Test
    fun bothScreensOfferSwappingAndOneScreen() =
        assertEquals(
            listOf(MenuAction.SCAN, MenuAction.SWAP, MenuAction.ONE_SCREEN, MenuAction.XBOX),
            menuActions(ViewState(), twoScreens = true),
        )

    @Test
    fun oneScreenOfTwoOffersBothScreensAndHiddenPanels() =
        assertEquals(
            listOf(MenuAction.SCAN, MenuAction.BOTH_SCREENS, MenuAction.SHOW_PANELS, MenuAction.STANDARD),
            menuActions(
                ViewState(screens = ScreenMode.ONE, panelHidden = true, buttons = ButtonLayout.STANDARD),
                twoScreens = true,
            ),
        )

    @Test
    fun aSingleDisplayOffersNoScreenChoices() {
        assertEquals(listOf(MenuAction.SCAN, MenuAction.XBOX), menuActions(ViewState(), twoScreens = false))
        assertEquals(
            listOf(MenuAction.SCAN, MenuAction.SHOW_PANELS, MenuAction.XBOX),
            menuActions(ViewState(panelHidden = true), twoScreens = false),
        )
    }

    @Test
    fun hiddenPanelsDontMatterWhenThePanelsHaveTheirOwnScreen() =
        assertEquals(
            listOf(MenuAction.SCAN, MenuAction.SWAP, MenuAction.ONE_SCREEN, MenuAction.XBOX),
            menuActions(ViewState(panelHidden = true), twoScreens = true),
        )

    @Test
    fun everyActionHasItsOwnLabel() =
        assertEquals(
            MenuAction.entries.size,
            MenuAction.entries
                .map(::actionLabel)
                .toSet()
                .size,
        )

    @Test
    fun theHintsFollowTheOpenOverlay() {
        assertEquals(libraryHints, hintsFor(null, screen))
        assertEquals(Hint(PadButton.A, HintAction.CHOOSE, primary = true), hintsFor(Overlay.Actions(), screen).last())
        val resume = hintsFor(Overlay.Resume(listOf(job())), screen)
        assertEquals(Hint(PadButton.START, HintAction.CONTINUE, primary = true), resume.last())
        assertEquals(true, Hint(PadButton.A, HintAction.PAUSE) in resume)
    }

    @Test
    fun jobsHaveOneNameEverywhere() {
        assertEquals(R.string.job_scan, jobName("scan"))
        assertEquals(R.string.job_data_pack, jobName("data-pack"))
        assertNull(jobName("something-else"))
    }

    @Test
    fun focusStopsAtTheEnds() {
        assertEquals(1, moved(0, PadButton.DOWN, 3))
        assertEquals(2, moved(2, PadButton.DOWN, 3))
        assertEquals(0, moved(0, PadButton.UP, 3))
        assertEquals(1, moved(2, PadButton.UP, 3))
        assertEquals(0, moved(0, PadButton.DOWN, 0))
    }

    private fun job() = JobLine(JobId("j"), "scan", JobState.QUEUED, 0, 3, null)
}
