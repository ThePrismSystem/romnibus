package io.github.theprismsystem.romnibus.core.hash

import java.io.ByteArrayInputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.CRC32
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RomHasherTest {
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    private fun generated(size: Int) = ByteArray(size) { (it * 31 + 7).toByte() }

    private fun hashesOf(bytes: ByteArray): Hashes {
        val crc = CRC32().apply { update(bytes) }

        fun hex(digest: String) = MessageDigest.getInstance(digest).digest(bytes).joinToString("") { "%02x".format(it) }
        return Hashes("%08x".format(crc.value), hex("MD5"), hex("SHA-1"))
    }

    private fun hash(
        bytes: ByteArray,
        rules: HashRules,
        input: InputStream = ByteArrayInputStream(bytes),
    ) = RomHasher.hash("rom", input, bytes.size.toLong(), rules)

    /** A stream that hands out at most three bytes per read, so byte groups straddle reads. */
    private class TrickleStream(
        input: InputStream,
    ) : FilterInputStream(input) {
        override fun read(
            b: ByteArray,
            off: Int,
            len: Int,
        ) = super.read(b, off, minOf(len, 3))
    }

    @Test
    fun hashesMatchKnownVectors() {
        val e = RomHasher.hash("abc", "abc".byteInputStream(), 3, HashRules())
        assertEquals("352441c2", e.crc32)
        assertEquals("900150983cd24fb0d6963f7d28e17f72", e.md5)
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", e.sha1)
        assertEquals(3, e.size)
        assertNull(e.alt)
    }

    @Test
    fun copierHeaderedFileGetsHeaderlessHashes() {
        val rom = generated(1024)
        val e = hash(ByteArray(512) + rom, HashRules(header = HeaderRule.COPIER_512))
        assertEquals(AltHashes(AltKind.Headerless(HeaderRule.COPIER_512), 1024, hashesOf(rom)), e.alt)
    }

    @Test
    fun aMissingHeaderMeansNoAlt() = assertNull(hash(generated(8208), HashRules(header = HeaderRule.INES)).alt)

    @Test
    fun v64FileGetsZ64Hashes() {
        val e = hash(bytes(0x37, 0x80, 0x40, 0x12, 0x01, 0x02, 0x03, 0x04), HashRules(n64 = true))
        assertEquals(AltHashes(AltKind.N64Normalized, 8, hashesOf(bytes(0x80, 0x37, 0x12, 0x40, 2, 1, 4, 3))), e.alt)
    }

    @Test
    fun littleEndianN64FileGetsZ64Hashes() {
        val e = hash(bytes(0x40, 0x12, 0x37, 0x80, 0x01, 0x02, 0x03, 0x04), HashRules(n64 = true))
        assertEquals(AltHashes(AltKind.N64Normalized, 8, hashesOf(bytes(0x80, 0x37, 0x12, 0x40, 4, 3, 2, 1))), e.alt)
    }

    @Test
    fun z64FileHasNoAlt() = assertNull(hash(bytes(0x80, 0x37, 0x12, 0x40, 1, 2, 3, 4), HashRules(n64 = true)).alt)

    @Test
    fun byteSwapSurvivesReadsOfOddLengths() {
        val rom = bytes(0x40, 0x12, 0x37, 0x80) + generated(1021)
        val z64 = rom.copyOf()
        for (word in 0 until z64.size / 4) z64.reverse(word * 4, word * 4 + 4)
        val e = hash(rom, HashRules(n64 = true), TrickleStream(ByteArrayInputStream(rom)))
        assertEquals(AltHashes(AltKind.N64Normalized, 1025, hashesOf(z64)), e.alt)
        assertEquals(hashesOf(rom).sha1, e.sha1)
        val v64 = bytes(0x37, 0x80, 0x40, 0x12) + generated(1021)
        val swapped = v64.copyOf()
        for (pair in 0 until swapped.size / 2) swapped.reverse(pair * 2, pair * 2 + 2)
        val v = hash(v64, HashRules(n64 = true), TrickleStream(ByteArrayInputStream(v64)))
        assertEquals(AltHashes(AltKind.N64Normalized, 1025, hashesOf(swapped)), v.alt)
    }

    @Test
    fun cgbFlagReadFromTheGameBoyHeader() {
        val rom = ByteArray(0x200).also { it[0x143] = 0xC0.toByte() }
        assertEquals(0xC0, hash(rom, HashRules(gb = true)).cgbFlag)
        assertNull(hash(rom.copyOf(0x100), HashRules(gb = true)).cgbFlag)
        assertNull(hash(rom, HashRules()).cgbFlag)
    }

    @Test
    fun hashesAStreamLongerThanIntMaxValue() {
        val length = Int.MAX_VALUE.toLong() + 2
        val zeros =
            object : InputStream() {
                var left = length

                override fun read() = if (left-- > 0) 0 else -1

                override fun read(
                    b: ByteArray,
                    off: Int,
                    len: Int,
                ): Int {
                    if (left == 0L) return -1
                    val n = minOf(len.toLong(), left).toInt()
                    b.fill(0, off, off + n)
                    left -= n
                    return n
                }
            }
        assertEquals(length, RomHasher.hash("big", zeros, length, HashRules()).size)
    }

    @Test
    fun aStreamShorterThanItsDeclaredSizeHasNoCgbFlag() {
        val rom = ByteArray(0x100)
        val e = RomHasher.hash("cut", ByteArrayInputStream(rom), 0x8000, HashRules(gb = true))
        assertNull(e.cgbFlag)
        assertEquals(0x100, e.size)
    }

    @Test
    fun aHeaderNeedsTheBytesToBeThere() {
        val ines = "NES\u001a".toByteArray(Charsets.ISO_8859_1) + ByteArray(6)
        assertNull(RomHasher.hash("cut", ByteArrayInputStream(ines), 8208, HashRules(header = HeaderRule.INES)).alt)
        val copier = generated(1000)
        assertNull(
            RomHasher.hash("cut", ByteArrayInputStream(copier), 1536, HashRules(header = HeaderRule.COPIER_512)).alt,
        )
    }

    @Test
    fun aReadOfNoBytesDoesNotEndTheHash() {
        val rom = generated(200_000)
        val stuttering =
            object : FilterInputStream(ByteArrayInputStream(rom)) {
                var turn = 0

                override fun read(
                    b: ByteArray,
                    off: Int,
                    len: Int,
                ) = if (turn++ % 2 == 1) 0 else super.read(b, off, len)
            }
        val e = RomHasher.hash("rom", stuttering, rom.size.toLong(), HashRules())
        assertEquals(hashesOf(rom).sha1, e.sha1)
        assertEquals(200_000, e.size)
    }
}
