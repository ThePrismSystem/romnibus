package io.github.theprismsystem.romnibus.core.view

import kotlin.test.Test
import kotlin.test.assertEquals

class ControllerKeyboardTest {
    private val last = KeyboardGrid.ROWS.lastIndex

    private fun KeyboardState.typing(button: PadButton) = (press(button) as KeyResult.Typing).state

    private fun KeyboardState.at() = KeyboardGrid.ROWS[row][column]

    @Test
    fun theDPadWrapsAtTheEdges() {
        val q = KeyboardState("", "")
        assertEquals("p", q.typing(PadButton.LEFT).at())
        assertEquals("q", q.typing(PadButton.LEFT).typing(PadButton.RIGHT).at())
        assertEquals("1", q.typing(PadButton.UP).at())
        assertEquals(last, q.typing(PadButton.UP).typing(PadButton.UP).row)
        // Down from Space wraps to the top row, over the middle of Space.
        assertEquals(
            "4",
            q
                .typing(PadButton.UP)
                .typing(PadButton.UP)
                .typing(PadButton.DOWN)
                .at(),
        )
        val done = KeyboardState("", "", row = last, column = 2)
        assertEquals(KeyboardGrid.SPACE, done.typing(PadButton.RIGHT).at())
        assertEquals(KeyboardGrid.DONE, done.typing(PadButton.RIGHT).typing(PadButton.LEFT).at())
    }

    @Test
    fun theLastRowHasThreeKeys() {
        assertEquals(listOf(KeyboardGrid.SPACE, KeyboardGrid.DELETE, KeyboardGrid.DONE), KeyboardGrid.ROWS.last())
        assertEquals(
            listOf("1234567890", "qwertyuiop", "asdfghjkl'", "zxcvbnm,.-"),
            KeyboardGrid.ROWS.dropLast(1).map { it.joinToString("") },
        )
        val space = KeyboardState("", "", row = last, column = 0)
        assertEquals(KeyboardGrid.DELETE, space.typing(PadButton.RIGHT).at())
        assertEquals(KeyboardGrid.DONE, space.typing(PadButton.RIGHT).typing(PadButton.RIGHT).at())
    }

    @Test
    fun movingDownLandsOnTheNearestKey() {
        val above = KeyboardState("", "", row = last - 1)
        assertEquals(KeyboardGrid.SPACE, above.copy(column = 0).typing(PadButton.DOWN).at())
        assertEquals(KeyboardGrid.SPACE, above.copy(column = 5).typing(PadButton.DOWN).at())
        assertEquals(KeyboardGrid.DELETE, above.copy(column = 6).typing(PadButton.DOWN).at())
        assertEquals(KeyboardGrid.DELETE, above.copy(column = 7).typing(PadButton.DOWN).at())
        assertEquals(KeyboardGrid.DONE, above.copy(column = 9).typing(PadButton.DOWN).at())
        // Leaving the last row lands over the middle of the key, and coming back lands on it again.
        val space = KeyboardState("", "", row = last, column = 0)
        assertEquals("v", space.typing(PadButton.UP).at())
        assertEquals(KeyboardGrid.SPACE, space.typing(PadButton.UP).typing(PadButton.DOWN).at())
        assertEquals("4", space.typing(PadButton.DOWN).at())
    }

    @Test
    fun aTypesTheKey() {
        val q = KeyboardState("ma", "")
        assertEquals("maq", q.typing(PadButton.A).text)
        val bottom = KeyboardState("ma", "", row = last)
        assertEquals("ma ", bottom.typing(PadButton.A).text)
        assertEquals("m", bottom.copy(column = 1).typing(PadButton.A).text)
        assertEquals(KeyResult.Done("ma"), bottom.copy(column = 2).press(PadButton.A))
    }

    @Test
    fun xDeletesAndYTypesASpace() {
        val state = KeyboardState("mario", "")
        assertEquals("mari", state.typing(PadButton.X).text)
        assertEquals("mario ", state.typing(PadButton.Y).text)
        assertEquals("", KeyboardState("", "").typing(PadButton.X).text)
        assertEquals(state, state.typing(PadButton.SELECT))
    }

    @Test
    fun startIsDone() {
        assertEquals(KeyResult.Done("zelda"), KeyboardState("zelda", "z").press(PadButton.START))
    }

    @Test
    fun bCancelsToTheTextFromBefore() {
        assertEquals(KeyResult.Cancelled("z"), KeyboardState("zelda", "z").press(PadButton.B))
    }
}
