package io.github.theprismsystem.romnibus.core.view

import kotlin.test.Test
import kotlin.test.assertEquals

class ScreenAssignmentTest {
    private fun screen(
        id: Int,
        width: Int,
        height: Int,
        isDefault: Boolean = false,
    ) = ScreenInfo(id, width, height, THOR_DPI, isDefault, isOn = true, isPrivate = false)

    private val thorTop = screen(0, 1920, 1080, isDefault = true)
    private val thorBottom = screen(2, 1240, 1080)

    @Test
    fun theThorPutsTheTableOnTheLargeScreen() =
        assertEquals(
            ScreenRoles(0, 2),
            ScreenAssignment.assign(listOf(thorTop, thorBottom), ScreenMode.AUTO, swapped = false),
        )

    @Test
    fun thePocketDsMappingFollowsSize() {
        val bottom = screen(0, 1240, 1080, isDefault = true)
        val top = screen(3, 1920, 1080)
        assertEquals(ScreenRoles(3, 0), ScreenAssignment.assign(listOf(bottom, top), ScreenMode.AUTO, swapped = false))
    }

    @Test
    fun oneDisplayHasNoPanels() =
        assertEquals(ScreenRoles(0, null), ScreenAssignment.assign(listOf(thorTop), ScreenMode.AUTO, swapped = false))

    @Test
    fun oneScreenModeLeavesTheSecondDisplayUnused() =
        assertEquals(
            ScreenRoles(0, null),
            ScreenAssignment.assign(listOf(thorTop, thorBottom), ScreenMode.ONE, swapped = false),
        )

    @Test
    fun swappingExchangesTheScreens() {
        assertEquals(
            ScreenRoles(2, 0),
            ScreenAssignment.assign(listOf(thorTop, thorBottom), ScreenMode.AUTO, swapped = true),
        )
        assertEquals(ScreenRoles(0, null), ScreenAssignment.assign(listOf(thorTop), ScreenMode.AUTO, swapped = true))
    }

    @Test
    fun aTieGoesToTheDefaultDisplay() {
        val other = screen(1, 1920, 1080)
        assertEquals(
            ScreenRoles(0, 1),
            ScreenAssignment.assign(listOf(other, thorTop), ScreenMode.AUTO, swapped = false),
        )
    }

    @Test
    fun aDisplayThatIsOffIsNotUsed() {
        val off = screen(2, 1240, 1080).copy(isOn = false)
        assertEquals(
            ScreenRoles(0, null),
            ScreenAssignment.assign(listOf(thorTop, off), ScreenMode.AUTO, swapped = false),
        )
        val largeButOff = screen(4, 2560, 1440).copy(isOn = false)
        assertEquals(
            ScreenRoles(0, null),
            ScreenAssignment.assign(listOf(thorTop, largeButOff), ScreenMode.AUTO, swapped = false),
        )
    }

    @Test
    fun aPrivateOrTinyDisplayIsNotUsed() {
        val private = screen(5, 1920, 1080).copy(isPrivate = true)
        val tiny = screen(6, 400, 400)
        assertEquals(200f, tiny.widthDp)
        assertEquals(
            ScreenRoles(0, null),
            ScreenAssignment.assign(listOf(thorTop, private, tiny), ScreenMode.AUTO, swapped = false),
        )
    }

    @Test
    fun withNothingUsableTheTableTakesTheDefaultDisplay() {
        val off = screen(0, 1920, 1080, isDefault = true).copy(isOn = false)
        assertEquals(ScreenRoles(0, null), ScreenAssignment.assign(listOf(off), ScreenMode.AUTO, swapped = false))
    }

    private companion object {
        const val THOR_DPI = 320
    }
}
