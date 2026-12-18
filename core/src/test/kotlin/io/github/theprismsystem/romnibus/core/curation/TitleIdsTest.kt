package io.github.theprismsystem.romnibus.core.curation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TitleIdsTest {
    @Test
    fun switchBaseUpdateAndDlc() {
        assertEquals(TitleId("0100ABCD12340000", TitleIdKind.BASE), TitleIds.parse("0100ABCD12340000"))
        assertEquals(TitleId("0100ABCD12340000", TitleIdKind.UPDATE), TitleIds.parse("0100abcd12340800"))
        assertEquals(TitleId("0100ABCD12340000", TitleIdKind.DLC), TitleIds.parse("0100ABCD12341001"))
        assertEquals(TitleId("0100ABCD12340000", TitleIdKind.DLC), TitleIds.parse("0100ABCD12341FFF"))
    }

    @Test
    fun threeDsBaseUpdateAndDlc() {
        assertEquals(TitleId("0004000000ABCD00", TitleIdKind.BASE), TitleIds.parse("0004000000ABCD00"))
        assertEquals(TitleId("0004000000ABCD00", TitleIdKind.UPDATE), TitleIds.parse("0004000E00ABCD00"))
        assertEquals(TitleId("0004000000ABCD00", TitleIdKind.DLC), TitleIds.parse("0004008c00abcd00"))
    }

    @Test
    fun otherIdsAreNotTitleIds() {
        assertNull(TitleIds.parse("0004001000021000"))
        assertNull(TitleIds.parse("0200ABCD12340000"))
        assertNull(TitleIds.parse("0100ABCD1234"))
        assertNull(TitleIds.parse("0100ABCD1234000G"))
    }
}
