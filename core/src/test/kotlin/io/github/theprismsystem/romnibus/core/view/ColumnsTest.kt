package io.github.theprismsystem.romnibus.core.view

import io.github.theprismsystem.romnibus.core.view.Column.GAME
import io.github.theprismsystem.romnibus.core.view.Column.LANGUAGE
import io.github.theprismsystem.romnibus.core.view.Column.REGION
import io.github.theprismsystem.romnibus.core.view.Column.REMARKS
import io.github.theprismsystem.romnibus.core.view.Column.SIZE
import kotlin.test.Test
import kotlin.test.assertEquals

class ColumnsTest {
    @Test
    fun twoScreensAtFontScaleOneShowEveryColumn() =
        assertEquals(
            ColumnLayout(listOf(GAME, REGION, LANGUAGE, SIZE, REMARKS), false),
            Columns.layout(TABLE, 1f, emptySet()),
        )

    @Test
    fun fontScaleOnePointThreeDropsLanguage() =
        assertEquals(ColumnLayout(listOf(GAME, REGION, SIZE, REMARKS), false), Columns.layout(TABLE, 1.3f, emptySet()))

    @Test
    fun fontScaleTwoFoldsRemarksAndKeepsRegion() =
        assertEquals(ColumnLayout(listOf(GAME, REGION), true), Columns.layout(TABLE, 2f, emptySet()))

    @Test
    fun oneScreenAtFontScaleOneKeepsRemarksOverRegion() =
        assertEquals(ColumnLayout(listOf(GAME, REMARKS), false), Columns.layout(ONE_SCREEN, 1f, emptySet()))

    @Test
    fun regionGoesWhenEvenFoldedRemarksLeaveNoRoom() =
        assertEquals(ColumnLayout(listOf(GAME), true), Columns.layout(ONE_SCREEN, 2f, emptySet()))

    @Test
    fun hiddenColumnsGoFirst() {
        assertEquals(
            ColumnLayout(listOf(GAME, LANGUAGE, SIZE, REMARKS), false),
            Columns.layout(TABLE, 1.3f, setOf(REGION)),
        )
        assertEquals(ColumnLayout(listOf(GAME, REGION), false), Columns.layout(TABLE, 2f, setOf(REMARKS)))
    }

    @Test
    fun gameAlwaysStays() =
        assertEquals(ColumnLayout(listOf(GAME), false), Columns.layout(100f, 1f, Column.entries.toSet()))

    private companion object {
        const val TABLE = 936f
        const val ONE_SCREEN = 531f
    }
}
