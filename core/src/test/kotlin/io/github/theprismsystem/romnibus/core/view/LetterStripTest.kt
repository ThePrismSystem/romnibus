package io.github.theprismsystem.romnibus.core.view

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LetterStripTest {
    @Test
    fun theStripRunsFromHashToZ() {
        assertEquals(listOf('#') + ('A'..'Z'), LetterStrip.letters)
        assertEquals('#', LetterStrip.at(0f, EXTENT))
        assertEquals('A', LetterStrip.at(LINE + 1, EXTENT))
        assertEquals('M', LetterStrip.at(LINE * 13 + 1, EXTENT))
        assertEquals('Z', LetterStrip.at(EXTENT - 1, EXTENT))
    }

    @Test
    fun touchesPastTheEndsClamp() {
        assertEquals('#', LetterStrip.at(-20f, EXTENT))
        assertEquals('Z', LetterStrip.at(EXTENT + 20, EXTENT))
    }

    @Test
    fun everyLetterFitsOnlyWithALineEach() {
        assertTrue(LetterStrip.fits(EXTENT, LINE))
        assertFalse(LetterStrip.fits(EXTENT - 1, LINE))
    }

    @Test
    fun theCompactMarkSitsInProportion() {
        assertEquals(0f, LetterStrip.place('#'))
        assertEquals(1f, LetterStrip.place('Z'))
        assertEquals(13f / 26, LetterStrip.place('M'))
    }

    private companion object {
        const val LINE = 10f
        const val EXTENT = 270f
    }
}
