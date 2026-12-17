package io.github.theprismsystem.romnibus.shell

import androidx.annotation.StringRes
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.view.ButtonLayout
import io.github.theprismsystem.romnibus.core.view.Hint
import io.github.theprismsystem.romnibus.core.view.HintAction
import io.github.theprismsystem.romnibus.core.view.JobLine
import io.github.theprismsystem.romnibus.core.view.LibraryScreen
import io.github.theprismsystem.romnibus.core.view.PadButton
import io.github.theprismsystem.romnibus.core.view.ScreenMode
import io.github.theprismsystem.romnibus.core.view.ViewState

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
}

/** What the actions menu can do. The button layout entries name the layout in use; choosing one switches it. */
enum class MenuAction { SCAN, SWAP, ONE_SCREEN, BOTH_SCREENS, SHOW_PANELS, XBOX, STANDARD }

/**
 * The actions for [state]: scanning always; swapping and the choice of one or two screens when a second display is
 * there; showing the panels when they're hidden beside the table; and the button layout.
 */
fun menuActions(
    state: ViewState,
    twoScreens: Boolean,
): List<MenuAction> =
    buildList {
        add(MenuAction.SCAN)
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
