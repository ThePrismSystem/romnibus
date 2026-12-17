package io.github.theprismsystem.romnibus.core.hash

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HeaderRuleTest {
    private fun prefix(
        magic: String,
        at: Int = 0,
    ): ByteArray {
        val bytes = ByteArray(RomHasher.PREFIX_BYTES)
        magic.toByteArray(Charsets.ISO_8859_1).copyInto(bytes, at)
        return bytes
    }

    @Test
    fun copierHeaderDetectedBySize() {
        assertEquals(512, HeaderRule.COPIER_512.headerLength(prefix(""), 1536))
        assertNull(HeaderRule.COPIER_512.headerLength(prefix(""), 2048))
    }

    @Test
    fun inesAndFwnesMagic() {
        assertEquals(16, HeaderRule.INES.headerLength(prefix("NES\u001a"), 8208))
        assertNull(HeaderRule.INES.headerLength(prefix(""), 8208))
        assertEquals(16, HeaderRule.FWNES.headerLength(prefix("FDS\u001a"), 65516))
    }

    @Test
    fun a78AndLynxMagic() {
        assertEquals(128, HeaderRule.A78.headerLength(prefix("ATARI7800", at = 1), 4224))
        assertEquals(64, HeaderRule.LYNX.headerLength(prefix("LYNX"), 4160))
    }

    @Test
    fun aFileThatIsOnlyAHeaderHasNone() = assertNull(HeaderRule.INES.headerLength(prefix("NES\u001a"), 16))
}
