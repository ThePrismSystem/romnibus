package io.github.theprismsystem.romnibus.core.view

/** Where controller input goes: the table, a panel, or the controller keyboard. */
enum class InputArea { TABLE, PANEL, KEYBOARD }

enum class HintAction {
    LETTER,
    SELECT,
    MARK_GROUP,
    PANELS,
    ACTIONS,
    BACK,
    CLEAR,
    SCAN,
    MOVE,
    CHOOSE,
    TYPE,
    DELETE,
    SPACE,
    DONE,
    CANCEL,
    PAUSE,
    CONTINUE,
    USE_FOLDER,
    INSTALL,
    CLOSE,
}

/** A button and what it does here; the [primary] hint sits at the right end of the hint bar. */
data class Hint(
    val button: PadButton,
    val action: HintAction,
    val primary: Boolean = false,
)

/** The hint bar's contents and the names printed on the buttons. */
object Hints {
    private val SWAPPED = mapOf(PadButton.A to "B", PadButton.B to "A", PadButton.X to "Y", PadButton.Y to "X")

    /** The hints for [area]. In the table, B clears a selection before it goes back. */
    fun of(
        area: InputArea,
        hasSelection: Boolean,
    ): List<Hint> =
        when (area) {
            InputArea.TABLE ->
                listOf(
                    Hint(PadButton.LEFT, HintAction.LETTER),
                    Hint(PadButton.A, HintAction.SELECT),
                    Hint(PadButton.Y, HintAction.MARK_GROUP),
                    Hint(PadButton.X, HintAction.PANELS),
                    Hint(PadButton.SELECT, HintAction.ACTIONS),
                    Hint(PadButton.B, if (hasSelection) HintAction.CLEAR else HintAction.BACK),
                    Hint(PadButton.START, HintAction.SCAN, primary = true),
                )
            InputArea.PANEL ->
                listOf(
                    Hint(PadButton.UP, HintAction.MOVE),
                    Hint(PadButton.A, HintAction.CHOOSE),
                    Hint(PadButton.B, HintAction.BACK),
                )
            InputArea.KEYBOARD ->
                listOf(
                    Hint(PadButton.A, HintAction.TYPE),
                    Hint(PadButton.X, HintAction.DELETE),
                    Hint(PadButton.Y, HintAction.SPACE),
                    Hint(PadButton.B, HintAction.CANCEL),
                    Hint(PadButton.START, HintAction.DONE, primary = true),
                )
        }

    /**
     * The name printed on the button that sends [button]'s key. The Standard layout prints A where Android's B key is
     * and X where its Y key is. The D-pad has no name; it's drawn.
     */
    fun label(
        button: PadButton,
        layout: ButtonLayout,
    ): String =
        when (button) {
            PadButton.A, PadButton.B, PadButton.X, PadButton.Y ->
                if (layout == ButtonLayout.STANDARD) SWAPPED.getValue(button) else button.name
            PadButton.SELECT -> "Select"
            PadButton.START -> "Start"
            PadButton.UP, PadButton.DOWN, PadButton.LEFT, PadButton.RIGHT -> ""
            PadButton.L1, PadButton.R1, PadButton.L2, PadButton.R2 -> button.name
        }
}
