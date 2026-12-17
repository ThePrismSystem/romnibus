package io.github.theprismsystem.romnibus.core.disc

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChdHeaderTest {
    private val raw = ByteArray(20) { 0x11 }
    private val combined = ByteArray(20) { 0x22 }
    private val parent = ByteArray(20) { 0x33 }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    private fun header(
        version: Int,
        length: Int,
        fill: ByteBuffer.() -> Unit,
    ): ByteArray =
        ByteBuffer
            .allocate(length)
            .order(ByteOrder.BIG_ENDIAN)
            .put("MComprHD".toByteArray(Charsets.US_ASCII))
            .putInt(length)
            .putInt(version)
            .apply(fill)
            .array()

    private fun ByteBuffer.putAt(
        offset: Int,
        bytes: ByteArray,
    ) = apply { bytes.forEachIndexed { i, b -> put(offset + i, b) } }

    private fun v5(parentSha1: ByteArray = parent) =
        header(5, 124) {
            putLong(32, 4_700_000_000)
            putAt(64, raw)
            putAt(84, combined)
            putAt(104, parentSha1)
        }

    private fun read(bytes: ByteArray) = ChdHeaders.read(bytes.inputStream())

    @Test
    fun readsAVersion5Header() =
        assertEquals(ChdHeader(5, 4_700_000_000, hex(raw), hex(combined), hex(parent)), read(v5()))

    @Test
    fun readsAVersion4Header() {
        val bytes =
            header(4, 108) {
                putLong(28, 650_000_000)
                putAt(48, combined)
                putAt(68, parent)
                putAt(88, raw)
            }
        assertEquals(ChdHeader(4, 650_000_000, hex(raw), hex(combined), hex(parent)), read(bytes))
    }

    @Test
    fun version3UsesItsSha1AsTheRawSha1() {
        val bytes =
            header(3, 120) {
                putLong(28, 1_000_000)
                putAt(80, raw)
                putAt(100, parent)
            }
        assertEquals(ChdHeader(3, 1_000_000, hex(raw), null, hex(parent)), read(bytes))
    }

    @Test
    fun aZeroParentIsNull() = assertNull(read(v5(parentSha1 = ByteArray(20)))?.parentSha1)

    @Test
    fun aFileWithoutTheTagIsNotAChd() {
        val bytes = v5().also { it[0] = 'X'.code.toByte() }
        assertNull(read(bytes))
        assertNull(read(ByteArray(0)))
    }

    @Test
    fun aShortHeaderIsNotAChd() {
        assertNull(read(v5().copyOf(100)))
        // Versions 1 and 2 have no SHA-1 to match.
        assertNull(read(header(2, 80) {}))
    }
}
