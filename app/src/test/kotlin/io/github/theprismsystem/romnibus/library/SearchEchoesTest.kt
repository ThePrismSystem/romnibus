package io.github.theprismsystem.romnibus.library

import kotlin.test.Test
import kotlin.test.assertEquals

class SearchEchoesTest {
    @Test
    fun typingFasterThanTheViewEchoesKeepsEveryKey() {
        val echoes = SearchEchoes("")
        assertEquals(true, echoes.typed("a"))
        assertEquals(true, echoes.typed(""))
        // The view echoes "a" after the field has gone back to empty: the field keeps what it has.
        assertEquals(false, echoes.fromElsewhere("a"))
        assertEquals(false, echoes.fromElsewhere(""))
        assertEquals(true, echoes.typed("g"))
        assertEquals(true, echoes.typed("go"))
        assertEquals(true, echoes.typed("gol"))
        // An echo can be skipped when the view's state moves on before it's read.
        assertEquals(false, echoes.fromElsewhere("go"))
        assertEquals(false, echoes.fromElsewhere("gol"))
    }

    @Test
    fun aSearchSetElsewhereReplacesTheFieldOnce() {
        val echoes = SearchEchoes("")
        echoes.typed("zel")
        assertEquals(true, echoes.fromElsewhere("mario"))
        // Putting it in the field changes the field, which isn't sent back.
        assertEquals(false, echoes.typed("mario"))
        assertEquals(false, echoes.fromElsewhere("mario"))
        // A reset elsewhere replaces it again.
        assertEquals(true, echoes.fromElsewhere(""))
    }
}
