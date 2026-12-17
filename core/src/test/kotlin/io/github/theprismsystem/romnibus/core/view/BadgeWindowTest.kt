package io.github.theprismsystem.romnibus.core.view

import kotlin.test.Test
import kotlin.test.assertEquals

class BadgeWindowTest {
    private val five = List(5) { 40 }

    @Test
    fun everyBadgeShowsWhenThereIsRoom() = assertEquals(0..2, BadgeWindow.fit(listOf(40, 40, 40), 1, 200, GAP))

    @Test
    fun theCurrentBadgeAlwaysShows() = assertEquals(1..1, BadgeWindow.fit(listOf(40, 100, 40), 1, 50, GAP))

    @Test
    fun neighboursJoinFromTheRightThenTheLeft() {
        assertEquals(2..3, BadgeWindow.fit(five, 2, 90, GAP))
        assertEquals(1..3, BadgeWindow.fit(five, 2, 130, GAP))
    }

    @Test
    fun aSideThatRunsOutLeavesTheRoomToTheOther() {
        assertEquals(0..2, BadgeWindow.fit(five, 0, 130, GAP))
        assertEquals(2..4, BadgeWindow.fit(five, 4, 130, GAP))
    }

    @Test
    fun aWideNeighbourIsPassedForANarrowOne() = assertEquals(0..1, BadgeWindow.fit(listOf(40, 40, 200), 1, 90, GAP))

    @Test
    fun withNoCurrentTheWindowStartsAtTheFirst() = assertEquals(0..1, BadgeWindow.fit(five, -1, 90, GAP))

    @Test
    fun noBadgesFitNothing() = assertEquals(IntRange.EMPTY, BadgeWindow.fit(emptyList(), 0, 100, GAP))

    private companion object {
        const val GAP = 5
    }
}
