package io.github.theprismsystem.romnibus.core.view

/** A controller button, named by the key Android sends. */
enum class PadButton { A, B, X, Y, L1, R1, L2, R2, SELECT, START, UP, DOWN, LEFT, RIGHT }

/**
 * The table's focus (a row index) and selection (file ids). While A is [held], moves set every row between [anchor]
 * and the focus to the state A gave the anchor ([heldSelects]), on top of the selection from [before] the press.
 */
data class TableCursor(
    val focus: Int?,
    val selected: Set<Long>,
    val anchor: Int? = null,
    val held: Boolean = false,
    val heldSelects: Boolean = true,
    val before: Set<Long> = emptySet(),
)

/** What a button asks of the shell rather than of the table. */
enum class ViewCommand {
    PREVIOUS_PLATFORM,
    NEXT_PLATFORM,
    PREVIOUS_PANEL,
    NEXT_PANEL,
    ACTIONS,
    PRIMARY,
    LEAVE,

    /** Gives the controller to the panels. */
    PANELS,

    /** Gives the controller back to the table. */
    TABLE,
}

data class PadResult(
    val cursor: TableCursor,
    val command: ViewCommand?,
)

/** The controller grammar of the library table. */
object PadInput {
    private val COMMANDS =
        mapOf(
            PadButton.L1 to ViewCommand.PREVIOUS_PLATFORM,
            PadButton.R1 to ViewCommand.NEXT_PLATFORM,
            PadButton.L2 to ViewCommand.PREVIOUS_PANEL,
            PadButton.R2 to ViewCommand.NEXT_PANEL,
            PadButton.SELECT to ViewCommand.ACTIONS,
            PadButton.START to ViewCommand.PRIMARY,
            PadButton.X to ViewCommand.PANELS,
        )

    /**
     * Up and Down move by a row and Left and Right by letter; A toggles the focused row and starts a range; Y marks
     * or clears every row of the focused game; B clears the selection, else leaves; X gives the panels the keys. The
     * other buttons give commands.
     */
    fun press(
        cursor: TableCursor,
        button: PadButton,
        rows: List<LibraryRow>,
        letters: List<Char> = LibraryTable.lettersOf(rows),
    ): PadResult {
        val at = cursor.copy(focus = if (rows.isEmpty()) null else cursor.focus?.coerceIn(0, rows.lastIndex))
        return when (button) {
            PadButton.UP, PadButton.DOWN, PadButton.LEFT, PadButton.RIGHT ->
                PadResult(
                    move(at, button, rows, letters),
                    null,
                )
            // Android repeats a held key; while A is held its repeats change nothing.
            PadButton.A -> PadResult(if (at.held) at else toggle(at, rows), null)
            PadButton.Y -> PadResult(markGame(at, rows), null)
            PadButton.B ->
                if (at.selected.isEmpty()) {
                    PadResult(at, ViewCommand.LEAVE)
                } else {
                    PadResult(released(at).copy(selected = emptySet()), null)
                }
            else -> PadResult(at, COMMANDS[button])
        }
    }

    /** Releasing A ends a range; other releases change nothing. */
    fun release(
        cursor: TableCursor,
        button: PadButton,
    ): TableCursor = if (button == PadButton.A) released(cursor) else cursor

    private fun released(cursor: TableCursor) =
        cursor.copy(anchor = null, held = false, heldSelects = true, before = emptySet())

    private fun move(
        at: TableCursor,
        button: PadButton,
        rows: List<LibraryRow>,
        letters: List<Char>,
    ): TableCursor {
        val from = at.focus ?: return at.copy(focus = if (rows.isEmpty()) null else 0)
        val to =
            when (button) {
                PadButton.UP -> (from - 1).coerceAtLeast(0)
                PadButton.DOWN -> (from + 1).coerceAtMost(rows.lastIndex)
                PadButton.LEFT -> LibraryTable.jumpIn(letters, from, -1)
                else -> LibraryTable.jumpIn(letters, from, 1)
            }
        val anchor = at.anchor?.coerceIn(0, rows.lastIndex)
        val moved = at.copy(focus = to)
        return if (at.held && anchor != null) moved.copy(selected = ranged(moved, anchor, to, rows)) else moved
    }

    private fun ranged(
        cursor: TableCursor,
        anchor: Int,
        focus: Int,
        rows: List<LibraryRow>,
    ): Set<Long> {
        val ids = rows.subList(minOf(anchor, focus), maxOf(anchor, focus) + 1).map { it.fileId }
        return if (cursor.heldSelects) cursor.before + ids else cursor.before - ids.toSet()
    }

    private fun toggle(
        at: TableCursor,
        rows: List<LibraryRow>,
    ): TableCursor {
        val focus = at.focus ?: return at
        val id = rows[focus].fileId
        val selects = id !in at.selected
        return at.copy(
            selected = if (selects) at.selected + id else at.selected - id,
            anchor = focus,
            held = true,
            heldSelects = selects,
            before = at.selected,
        )
    }

    private fun markGame(
        at: TableCursor,
        rows: List<LibraryRow>,
    ): TableCursor {
        val focus = at.focus ?: return at
        val title = rows[focus].title
        val ids = rows.filter { it.title == title }.map { it.fileId }.toSet()
        return at.copy(selected = if (at.selected.containsAll(ids)) at.selected - ids else at.selected + ids)
    }
}
