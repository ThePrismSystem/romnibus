package io.github.theprismsystem.romnibus.core.view

import io.github.theprismsystem.romnibus.core.hash.Container
import io.github.theprismsystem.romnibus.core.library.FileKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PadInputTest {
    private fun row(
        id: Long,
        title: String,
    ) = LibraryRow(
        fileId = id,
        rootId = 1,
        folder = "snes",
        relPath = "$title $id.sfc",
        kind = FileKind.ROM,
        container = Container.RAW,
        hashes = null,
        title = title,
        matched = true,
        regions = emptyList(),
        languages = emptyList(),
        size = 16,
        remark = null,
        identity = null,
    )

    // Ids 10 to 15: two Alpha rows, a Bravo row, two Charlie rows and a Delta row.
    private val rows =
        listOf(
            row(10, "Alpha"),
            row(11, "Alpha"),
            row(12, "Bravo"),
            row(13, "Charlie"),
            row(14, "Charlie"),
            row(15, "Delta"),
        )

    private fun press(
        cursor: TableCursor,
        vararg buttons: PadButton,
    ) = buttons.fold(cursor) { at, button -> PadInput.press(at, button, rows).cursor }

    private val top = TableCursor(focus = 0, selected = emptySet())

    @Test
    fun downAndUpMoveFocusInsideTheRows() {
        assertEquals(1, press(top, PadButton.DOWN).focus)
        assertEquals(0, press(top, PadButton.UP).focus)
        assertEquals(5, press(top.copy(focus = 5), PadButton.DOWN).focus)
        assertEquals(4, press(top.copy(focus = 5), PadButton.UP).focus)
        assertEquals(0, press(TableCursor(focus = null, selected = emptySet()), PadButton.DOWN).focus)
        assertEquals(5, press(top.copy(focus = 9), PadButton.DOWN).focus)
    }

    @Test
    fun leftAndRightJumpByLetter() {
        assertEquals(2, press(top, PadButton.RIGHT).focus)
        assertEquals(3, press(top, PadButton.RIGHT, PadButton.RIGHT).focus)
        assertEquals(2, press(top.copy(focus = 4), PadButton.LEFT).focus)
        assertEquals(0, press(top, PadButton.LEFT).focus)
    }

    @Test
    fun aTogglesTheFocusedRow() {
        val on = press(top.copy(focus = 2), PadButton.A)
        assertEquals(setOf(12L), on.selected)
        val off = PadInput.press(PadInput.release(on, PadButton.A), PadButton.A, rows).cursor
        assertEquals(emptySet(), off.selected)
    }

    @Test
    fun holdingAWhileMovingSelectsARange() {
        val held = press(top.copy(focus = 1), PadButton.A, PadButton.DOWN, PadButton.DOWN)
        assertEquals(setOf(11L, 12L, 13L), held.selected)
        assertTrue(held.held)
        assertEquals(setOf(11L, 12L), press(held, PadButton.UP).selected)
        assertEquals(setOf(10L, 11L), press(held, PadButton.UP, PadButton.UP, PadButton.UP).selected)
    }

    @Test
    fun holdingAFromASelectedRowClearsTheRange() {
        val start = top.copy(focus = 1, selected = setOf(10L, 11L, 12L, 13L))
        val held = press(start, PadButton.A, PadButton.DOWN)
        assertFalse(held.heldSelects)
        assertEquals(setOf(10L, 13L), held.selected)
    }

    @Test
    fun aRangeKeepsWhatWasSelectedBefore() {
        val start = top.copy(focus = 2, selected = setOf(15L))
        assertEquals(setOf(12L, 13L, 14L, 15L), press(start, PadButton.A, PadButton.DOWN, PadButton.DOWN).selected)
        assertEquals(
            setOf(12L, 15L),
            press(start, PadButton.A, PadButton.DOWN, PadButton.DOWN, PadButton.UP, PadButton.UP).selected,
        )
    }

    @Test
    fun releasingAEndsTheRange() {
        val released = PadInput.release(press(top, PadButton.A), PadButton.A)
        assertFalse(released.held)
        assertEquals(setOf(10L, 11L), press(released, PadButton.DOWN).let { press(it, PadButton.A) }.selected)
        assertEquals(setOf(10L), press(released, PadButton.DOWN, PadButton.DOWN).selected)
        assertEquals(released, PadInput.release(released, PadButton.B))
    }

    @Test
    fun yMarksEveryRowOfTheGame() =
        assertEquals(setOf(13L, 14L, 15L), press(top.copy(focus = 4, selected = setOf(15L)), PadButton.Y).selected)

    @Test
    fun yClearsAMarkedGame() =
        assertEquals(setOf(15L), press(top.copy(focus = 3, selected = setOf(13L, 14L, 15L)), PadButton.Y).selected)

    @Test
    fun bClearsTheSelectionFirst() {
        val result = PadInput.press(top.copy(selected = setOf(12L)), PadButton.B, rows)
        assertEquals(emptySet(), result.cursor.selected)
        assertNull(result.command)
    }

    @Test
    fun bWithNothingSelectedLeaves() = assertEquals(ViewCommand.LEAVE, PadInput.press(top, PadButton.B, rows).command)

    @Test
    fun xGivesThePanelsTheKeys() = assertEquals(ViewCommand.PANELS, PadInput.press(top, PadButton.X, rows).command)

    @Test
    fun shouldersAndMenusGiveCommands() {
        val commands =
            mapOf(
                PadButton.L1 to ViewCommand.PREVIOUS_PLATFORM,
                PadButton.R1 to ViewCommand.NEXT_PLATFORM,
                PadButton.L2 to ViewCommand.PREVIOUS_PANEL,
                PadButton.R2 to ViewCommand.NEXT_PANEL,
                PadButton.SELECT to ViewCommand.ACTIONS,
                PadButton.START to ViewCommand.PRIMARY,
            )
        commands.forEach { (button, command) ->
            val result = PadInput.press(top, button, rows)
            assertEquals(command, result.command, button.name)
            assertEquals(top, result.cursor)
        }
    }

    @Test
    fun anEmptyTableHasNoFocus() {
        PadButton.entries.filter { it != PadButton.B }.forEach { button ->
            val result = PadInput.press(TableCursor(focus = 3, selected = emptySet()), button, emptyList())
            assertNull(result.cursor.focus, button.name)
            assertEquals(emptySet(), result.cursor.selected, button.name)
        }
    }

    @Test
    fun aRepeatedAWhileHeldChangesNothing() {
        val held = press(top.copy(focus = 1), PadButton.A)
        assertEquals(held, PadInput.press(held, PadButton.A, rows).cursor)
        assertEquals(setOf(11L, 12L), press(held, PadButton.A, PadButton.DOWN).selected)
    }

    @Test
    fun lettersGivenWithTheRowsDecideTheJumps() {
        val letters = listOf('A', 'B', 'B', 'B', 'C', 'C')
        assertEquals(4, PadInput.press(top.copy(focus = 1), PadButton.RIGHT, rows, letters).cursor.focus)
        assertEquals(listOf('A', 'A', 'B', 'C', 'C', 'D'), LibraryTable.lettersOf(rows))
    }
}
