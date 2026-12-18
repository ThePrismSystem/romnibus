package io.github.theprismsystem.romnibus.core.view

/**
 * The controller keyboard's keys: four rows of ten characters, then Space, Delete and Done. The last row's keys stand
 * for actions; the screens draw them with their names.
 */
object KeyboardGrid {
    const val SPACE = " "
    const val DELETE = "\b"
    const val DONE = "\n"

    val ROWS: List<List<String>> =
        listOf("1234567890", "qwertyuiop", "asdfghjkl'", "zxcvbnm,.-").map { row -> row.map(Char::toString) } +
            listOf(listOf(SPACE, DELETE, DONE))

    /** The columns of the rows above that each key of the last row sits under: Space the first six, then two each. */
    val SPANS = listOf(0..5, 6..7, 8..9)

    internal val LAST = ROWS.lastIndex
}

/** The text being typed, the text from before the keyboard opened, and the focused key. */
data class KeyboardState(
    val text: String,
    val original: String,
    val row: Int = 1,
    val column: Int = 0,
)

/** What a button press on the keyboard leads to. */
sealed interface KeyResult {
    data class Typing(
        val state: KeyboardState,
    ) : KeyResult

    data class Done(
        val text: String,
    ) : KeyResult

    data class Cancelled(
        val original: String,
    ) : KeyResult
}

/**
 * The D-pad moves between keys and wraps at the edges; moving onto the last row lands on the key under the column,
 * and leaving it lands over the middle of the key. A types the focused key, X deletes, Y types a space, Start is
 * Done and B cancels, giving back the text from before. Other buttons do nothing.
 */
fun KeyboardState.press(button: PadButton): KeyResult =
    when (button) {
        PadButton.UP -> KeyResult.Typing(toRow(row - 1))
        PadButton.DOWN -> KeyResult.Typing(toRow(row + 1))
        PadButton.LEFT -> KeyResult.Typing(copy(column = (column - 1).mod(KeyboardGrid.ROWS[row].size)))
        PadButton.RIGHT -> KeyResult.Typing(copy(column = (column + 1).mod(KeyboardGrid.ROWS[row].size)))
        PadButton.A -> type(KeyboardGrid.ROWS[row][column])
        PadButton.X -> type(KeyboardGrid.DELETE)
        PadButton.Y -> type(KeyboardGrid.SPACE)
        PadButton.START -> KeyResult.Done(text)
        PadButton.B -> KeyResult.Cancelled(original)
        else -> KeyResult.Typing(this)
    }

private fun KeyboardState.type(key: String): KeyResult =
    when (key) {
        KeyboardGrid.DONE -> KeyResult.Done(text)
        KeyboardGrid.DELETE -> KeyResult.Typing(copy(text = text.dropLast(1)))
        else -> KeyResult.Typing(copy(text = text + key))
    }

private fun KeyboardState.toRow(target: Int): KeyboardState {
    val to = target.mod(KeyboardGrid.ROWS.size)
    val column =
        when {
            to == KeyboardGrid.LAST -> KeyboardGrid.SPANS.indexOfFirst { this.column in it }
            row == KeyboardGrid.LAST -> KeyboardGrid.SPANS[this.column].let { it.first + (it.last - it.first + 1) / 2 }
            else -> this.column
        }
    return copy(row = to, column = column)
}
