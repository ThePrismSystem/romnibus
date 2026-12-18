package io.github.theprismsystem.romnibus.core.view

import kotlin.test.Test
import kotlin.test.assertEquals

class HintsTest {
    @Test
    fun theTableHintsEndWithScan() {
        assertEquals(
            listOf(
                Hint(PadButton.LEFT, HintAction.LETTER),
                Hint(PadButton.A, HintAction.SELECT),
                Hint(PadButton.Y, HintAction.MARK_GROUP),
                Hint(PadButton.X, HintAction.PANELS),
                Hint(PadButton.SELECT, HintAction.ACTIONS),
                Hint(PadButton.B, HintAction.BACK),
                Hint(PadButton.START, HintAction.SCAN, primary = true),
            ),
            Hints.of(InputArea.TABLE, hasSelection = false),
        )
    }

    @Test
    fun bClearsWhenRowsAreSelected() =
        assertEquals(
            Hint(PadButton.B, HintAction.CLEAR),
            Hints.of(InputArea.TABLE, hasSelection = true).single { it.button == PadButton.B },
        )

    @Test
    fun thePanelHints() =
        assertEquals(
            listOf(
                Hint(PadButton.UP, HintAction.MOVE),
                Hint(PadButton.A, HintAction.CHOOSE),
                Hint(PadButton.B, HintAction.BACK),
            ),
            Hints.of(InputArea.PANEL, hasSelection = true),
        )

    @Test
    fun theKeyboardHints() =
        assertEquals(
            listOf(
                Hint(PadButton.A, HintAction.TYPE),
                Hint(PadButton.X, HintAction.DELETE),
                Hint(PadButton.Y, HintAction.SPACE),
                Hint(PadButton.B, HintAction.CANCEL),
                Hint(PadButton.START, HintAction.DONE, primary = true),
            ),
            Hints.of(InputArea.KEYBOARD, hasSelection = false),
        )

    @Test
    fun theStandardLayoutSwapsTheFaceButtons() {
        val xbox = listOf(PadButton.A, PadButton.B, PadButton.X, PadButton.Y).map { Hints.label(it, ButtonLayout.XBOX) }
        val standard =
            listOf(
                PadButton.A,
                PadButton.B,
                PadButton.X,
                PadButton.Y,
            ).map { Hints.label(it, ButtonLayout.STANDARD) }
        assertEquals(listOf("A", "B", "X", "Y"), xbox)
        assertEquals(listOf("B", "A", "Y", "X"), standard)
    }

    @Test
    fun selectAndStartKeepTheirNames() {
        ButtonLayout.entries.forEach { layout ->
            assertEquals("Select", Hints.label(PadButton.SELECT, layout))
            assertEquals("Start", Hints.label(PadButton.START, layout))
            assertEquals("L1", Hints.label(PadButton.L1, layout))
            assertEquals("", Hints.label(PadButton.LEFT, layout))
        }
    }
}
