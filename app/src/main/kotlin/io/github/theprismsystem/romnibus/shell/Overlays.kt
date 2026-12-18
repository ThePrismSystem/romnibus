package io.github.theprismsystem.romnibus.shell

import androidx.annotation.StringRes
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.jobs.JobState
import io.github.theprismsystem.romnibus.core.pack.PackCheck
import io.github.theprismsystem.romnibus.core.view.ButtonLayout
import io.github.theprismsystem.romnibus.core.view.Hint
import io.github.theprismsystem.romnibus.core.view.HintAction
import io.github.theprismsystem.romnibus.core.view.JobLine
import io.github.theprismsystem.romnibus.core.view.LibraryScreen
import io.github.theprismsystem.romnibus.core.view.PadButton
import io.github.theprismsystem.romnibus.core.view.ScreenMode
import io.github.theprismsystem.romnibus.core.view.ViewState
import io.github.theprismsystem.romnibus.roots.RootsPage

/** The job queue as the screens show it, read again once a second while a screen is started. */
data class JobsNow(
    val lines: List<JobLine> = emptyList(),
    val current: JobLine? = null,
    val waiting: Int = 0,
)

/** What opens over the library, with its focused line: the actions menu or the resume prompt. */
sealed interface Overlay {
    val focus: Int

    data class Actions(
        override val focus: Int = 0,
    ) : Overlay

    /** The jobs a closed app left queued or running, and those the user marked to stay paused. */
    data class Resume(
        val jobs: List<JobLine>,
        val paused: Set<JobId> = emptySet(),
        override val focus: Int = 0,
    ) : Overlay

    /** The library folders screen at [page]. */
    data class Roots(
        val page: RootsPage,
        override val focus: Int = 0,
    ) : Overlay

    /** A data pack check and what it found. */
    data class Pack(
        val state: PackState,
    ) : Overlay {
        override val focus: Int = 0
    }
}

/** Where a data pack check is. */
sealed interface PackState {
    data object Checking : PackState

    data class Found(
        val check: PackCheck.Available,
    ) : PackState

    data object UpToDate : PackState

    /** The pack couldn't be fetched, for the plain [reason] given. */
    data class Failed(
        val reason: String,
    ) : PackState
}

/** What the actions menu can do. The button layout entries name the layout in use; choosing one switches it. */
enum class MenuAction {
    SCAN,
    SEARCH,
    LIBRARY_FOLDERS,
    DATA_PACK,
    SWAP,
    ONE_SCREEN,
    BOTH_SCREENS,
    SHOW_PANELS,
    XBOX,
    STANDARD,
}

/**
 * The actions for [state]: scanning and searching always (on one screen, the menu is how the controller reaches the
 * search); swapping and the choice of one or two screens when a second display is
 * there; showing the panels when they're hidden beside the table; and the button layout.
 */
fun menuActions(
    state: ViewState,
    twoScreens: Boolean,
): List<MenuAction> =
    buildList {
        add(MenuAction.SCAN)
        add(MenuAction.SEARCH)
        add(MenuAction.LIBRARY_FOLDERS)
        add(MenuAction.DATA_PACK)
        val both = twoScreens && state.screens == ScreenMode.AUTO
        if (both) add(MenuAction.SWAP)
        if (twoScreens) add(if (both) MenuAction.ONE_SCREEN else MenuAction.BOTH_SCREENS)
        if (state.panelHidden && !both) add(MenuAction.SHOW_PANELS)
        add(if (state.buttons == ButtonLayout.XBOX) MenuAction.XBOX else MenuAction.STANDARD)
    }

@StringRes
fun actionLabel(action: MenuAction): Int =
    when (action) {
        MenuAction.SCAN -> R.string.job_scan
        MenuAction.SEARCH -> R.string.action_search
        MenuAction.LIBRARY_FOLDERS -> R.string.action_library_folders
        MenuAction.DATA_PACK -> R.string.action_data_pack
        MenuAction.SWAP -> R.string.action_swap
        MenuAction.ONE_SCREEN -> R.string.action_one_screen
        MenuAction.BOTH_SCREENS -> R.string.action_both_screens
        MenuAction.SHOW_PANELS -> R.string.action_show_panels
        MenuAction.XBOX -> R.string.action_buttons_xbox
        MenuAction.STANDARD -> R.string.action_buttons_standard
    }

/** The hints for whatever has the keys: the open overlay, or else the library. */
fun hintsFor(
    overlay: Overlay?,
    screen: LibraryScreen,
): List<Hint> =
    when (overlay) {
        null -> screen.hints
        is Overlay.Actions ->
            listOf(
                Hint(PadButton.UP, HintAction.MOVE),
                Hint(PadButton.B, HintAction.CANCEL),
                Hint(PadButton.A, HintAction.CHOOSE, primary = true),
            )
        is Overlay.Resume ->
            listOf(
                Hint(PadButton.UP, HintAction.MOVE),
                Hint(PadButton.A, HintAction.PAUSE),
                Hint(PadButton.START, HintAction.CONTINUE, primary = true),
            )
        is Overlay.Roots -> rootsHints(overlay.page)
        is Overlay.Pack ->
            buildList {
                add(Hint(PadButton.B, HintAction.CLOSE))
                if (overlay.state is PackState.Found) add(Hint(PadButton.A, HintAction.INSTALL, primary = true))
            }
    }

// In the browser, Y uses the folder it's in; at the top it lists volumes, which A opens.
private fun rootsHints(page: RootsPage): List<Hint> {
    val inside = page is RootsPage.Browse && page.at != null
    return listOf(
        Hint(PadButton.UP, HintAction.MOVE),
        Hint(PadButton.B, if (page is RootsPage.Roots) HintAction.CLOSE else HintAction.BACK),
        if (inside) Hint(PadButton.A, HintAction.CHOOSE) else Hint(PadButton.A, HintAction.CHOOSE, primary = true),
    ) + listOfNotNull(Hint(PadButton.Y, HintAction.USE_FOLDER, primary = true).takeIf { inside })
}

/** What the Jobs panel offers to do with a job. */
enum class JobAction { PAUSE, RESUME, RETRY }

/** Pause while a job waits or runs, Resume once it's paused, Retry once it's failed, and nothing once it's done. */
fun actionFor(state: JobState): JobAction? =
    when (state) {
        JobState.QUEUED, JobState.RUNNING -> JobAction.PAUSE
        JobState.PAUSED -> JobAction.RESUME
        JobState.FAILED -> JobAction.RETRY
        JobState.DONE -> null
    }

private val LIBRARY_WORK = setOf("scan", "data-pack")

/**
 * Whether a scan or a data pack install is done in [after] that wasn't in the read [before], so the library changed. A
 * job can be queued and done between two reads, so it needn't have been seen unfinished. With no read before, the
 * library has just been loaded, so nothing done changes it.
 */
fun finishedLibraryWork(
    before: List<JobLine>?,
    after: List<JobLine>,
): Boolean {
    if (before == null) return false
    val done = before.filter { it.state == JobState.DONE }.map { it.id }.toSet()
    return after.any { it.kind in LIBRARY_WORK && it.state == JobState.DONE && it.id !in done }
}

/** What a job is called on every screen: in the queue, the strip, the prompt and the hint that starts it. */
@StringRes
fun jobName(kind: String): Int? =
    when (kind) {
        "scan" -> R.string.job_scan
        "data-pack" -> R.string.job_data_pack
        else -> null
    }

/** [focus] moved one line up or down by [button] in a list of [size] lines, stopping at the ends. */
fun moved(
    focus: Int,
    button: PadButton,
    size: Int,
) = (focus + if (button == PadButton.UP) -1 else 1).coerceIn(0, (size - 1).coerceAtLeast(0))
