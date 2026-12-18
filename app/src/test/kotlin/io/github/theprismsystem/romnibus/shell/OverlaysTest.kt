package io.github.theprismsystem.romnibus.shell

import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.jobs.JobState
import io.github.theprismsystem.romnibus.core.pack.DataPackManifest
import io.github.theprismsystem.romnibus.core.pack.PackCheck
import io.github.theprismsystem.romnibus.core.pack.PackRelease
import io.github.theprismsystem.romnibus.core.view.ButtonLayout
import io.github.theprismsystem.romnibus.core.view.Hint
import io.github.theprismsystem.romnibus.core.view.HintAction
import io.github.theprismsystem.romnibus.core.view.InputArea
import io.github.theprismsystem.romnibus.core.view.JobLine
import io.github.theprismsystem.romnibus.core.view.LibraryScreen
import io.github.theprismsystem.romnibus.core.view.PadButton
import io.github.theprismsystem.romnibus.core.view.ScreenMode
import io.github.theprismsystem.romnibus.core.view.ViewState
import io.github.theprismsystem.romnibus.roots.Access
import io.github.theprismsystem.romnibus.roots.Folder
import io.github.theprismsystem.romnibus.roots.RootsPage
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
            listOf(*LIBRARY, MenuAction.SWAP, MenuAction.ONE_SCREEN, MenuAction.XBOX),
            menuActions(ViewState(), twoScreens = true),
        )

    @Test
    fun oneScreenOfTwoOffersBothScreensAndHiddenPanels() =
        assertEquals(
            listOf(*LIBRARY, MenuAction.BOTH_SCREENS, MenuAction.SHOW_PANELS, MenuAction.STANDARD),
            menuActions(
                ViewState(screens = ScreenMode.ONE, panelHidden = true, buttons = ButtonLayout.STANDARD),
                twoScreens = true,
            ),
        )

    @Test
    fun aSingleDisplayOffersNoScreenChoices() {
        assertEquals(listOf(*LIBRARY, MenuAction.XBOX), menuActions(ViewState(), twoScreens = false))
        assertEquals(
            listOf(*LIBRARY, MenuAction.SHOW_PANELS, MenuAction.XBOX),
            menuActions(ViewState(panelHidden = true), twoScreens = false),
        )
    }

    @Test
    fun hiddenPanelsDontMatterWhenThePanelsHaveTheirOwnScreen() =
        assertEquals(
            listOf(*LIBRARY, MenuAction.SWAP, MenuAction.ONE_SCREEN, MenuAction.XBOX),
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
    fun theRootsScreenHintsUsingAFolderOnlyInsideOne() {
        val from = RootsPage.Roots(emptyList(), Access(allFiles = true, canAsk = true))
        val volume = Folder("Internal storage", "/storage/emulated/0")
        val top = Overlay.Roots(RootsPage.Browse(listOf(volume), emptyList(), listOf(volume), from))
        val inside = Overlay.Roots(RootsPage.Browse(listOf(volume), listOf(volume), emptyList(), from))
        val use = Hint(PadButton.Y, HintAction.USE_FOLDER, primary = true)
        assertEquals(false, use in hintsFor(top, screen))
        assertEquals(use, hintsFor(inside, screen).last())
        assertEquals(Hint(PadButton.A, HintAction.CHOOSE, primary = true), hintsFor(Overlay.Roots(from), screen).last())
        assertEquals(true, Hint(PadButton.B, HintAction.CLOSE) in hintsFor(Overlay.Roots(from), screen))
        assertEquals(true, Hint(PadButton.B, HintAction.BACK) in hintsFor(inside, screen))
    }

    @Test
    fun thePackPromptOffersAnInstallOnlyWhenThereIsOne() {
        val found =
            PackState.Found(
                PackCheck.Available(
                    PackRelease("data-2026.12.21", MANIFEST, emptyMap()),
                    emptyList(),
                    emptyList(),
                    false,
                ),
            )
        assertEquals(
            Hint(PadButton.A, HintAction.INSTALL, primary = true),
            hintsFor(Overlay.Pack(found), screen).last(),
        )
        assertEquals(listOf(Hint(PadButton.B, HintAction.CLOSE)), hintsFor(Overlay.Pack(PackState.UpToDate), screen))
        assertEquals(listOf(Hint(PadButton.B, HintAction.CLOSE)), hintsFor(Overlay.Pack(PackState.Checking), screen))
        val failed = Overlay.Pack(PackState.Failed("offline"))
        assertEquals(listOf(Hint(PadButton.B, HintAction.CLOSE)), hintsFor(failed, screen))
        assertEquals(0, failed.focus)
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

    private companion object {
        val MANIFEST = DataPackManifest(1, "2026.12.21", emptyList(), emptyList())
        val LIBRARY = arrayOf(MenuAction.SCAN, MenuAction.SEARCH, MenuAction.LIBRARY_FOLDERS, MenuAction.DATA_PACK)
    }

    @Test
    fun aJobOffersPauseResumeOrRetryByItsState() {
        assertEquals(
            mapOf(
                JobState.QUEUED to JobAction.PAUSE,
                JobState.RUNNING to JobAction.PAUSE,
                JobState.PAUSED to JobAction.RESUME,
                JobState.FAILED to JobAction.RETRY,
                JobState.DONE to null,
            ),
            JobState.entries.associateWith { actionFor(it) },
        )
    }

    @Test
    fun aScanOrPackDoneSinceTheLastReadRefreshesTheLibrary() {
        val scan = job().copy(state = JobState.RUNNING)
        val pack = job().copy(id = JobId("p"), kind = "data-pack", state = JobState.RUNNING)
        val other = job().copy(id = JobId("o"), kind = "convert", state = JobState.RUNNING)
        val done = scan.copy(state = JobState.DONE)
        assertEquals(true, finishedLibraryWork(listOf(scan), listOf(done)))
        assertEquals(true, finishedLibraryWork(listOf(pack), listOf(pack.copy(state = JobState.DONE))))
        // Queued and done between two reads, or while no screen was reading, it was never seen unfinished.
        assertEquals(true, finishedLibraryWork(emptyList(), listOf(done)))
        assertEquals(false, finishedLibraryWork(listOf(other), listOf(other.copy(state = JobState.DONE))))
        assertEquals(false, finishedLibraryWork(listOf(scan), listOf(scan)))
        assertEquals(false, finishedLibraryWork(listOf(done), listOf(done)))
        // The first read finds the library just loaded, so jobs done before it change nothing.
        assertEquals(false, finishedLibraryWork(null, listOf(done)))
    }

    private fun job() = JobLine(JobId("j"), "scan", JobState.QUEUED, 0, 3, null)
}
