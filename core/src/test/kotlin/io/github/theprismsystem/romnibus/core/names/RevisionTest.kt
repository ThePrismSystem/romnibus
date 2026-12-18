package io.github.theprismsystem.romnibus.core.names

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RevisionTest {
    private fun revision(name: String) = parseName(name).revision

    @Test
    fun anOriginalIsOlderThanRev1() {
        assertTrue(Revision.ORIGINAL < revision("Game (USA) (Rev 1)"))
        assertEquals(Revision.ORIGINAL, revision("Game (USA)"))
        assertEquals(0, Revision.ORIGINAL.compareTo(revision("Game (Japan)")))
    }

    @Test
    fun revAIsOlderThanRevB() {
        assertTrue(revision("Game (USA) (Rev A)") < revision("Game (USA) (Rev B)"))
        assertTrue(revision("Game (USA) (Rev 0A)") < revision("Game (USA) (Rev 1)"))
    }

    @Test
    fun v1Point10IsNewerThanV1Point9() {
        assertTrue(revision("Game (USA) (v1.10)") > revision("Game (USA) (v1.9)"))
        assertTrue(revision("Game (USA) (v1.1)") < revision("Game (USA) (v1.1.1)"))
    }

    @Test
    fun datesOrderByDay() {
        assertTrue(revision("Game (USA) (2001-03-14)") < revision("Game (USA) (2001-03-15)"))
        assertTrue(revision("Game (USA) (2001-03)") < revision("Game (USA) (2001-03-14)"))
        assertTrue(revision("Game (USA) (20011231)") < revision("Game (USA) (2002-01-01)"))
    }

    @Test
    fun aMissingKeyIsOlder() {
        assertTrue(revision("Game (USA) (Rev 1)") < revision("Game (USA) (Rev 1) (Build 2)"))
        assertTrue(revision("Game (USA) (Rev 2)") > revision("Game (USA) (Rev 1) (Build 2)"))
        assertEquals(revision("Game (USA) (Rev 1)"), revision("Game (Europe) (Rev 1)"))
    }
}
