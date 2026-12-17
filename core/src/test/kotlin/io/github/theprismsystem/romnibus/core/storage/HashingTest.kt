package io.github.theprismsystem.romnibus.core.storage

import java.io.ByteArrayInputStream
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals

class HashingTest {
    @Test
    fun sha1OfEmptyInput() =
        assertEquals("da39a3ee5e6b4b0d3255bfef95601890afd80709", Hashing.sha1(ByteArrayInputStream(ByteArray(0))))

    @Test
    fun sha256OfAbc() =
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Hashing.sha256("abc".byteInputStream()),
        )

    @Test
    fun sha1OfAbc() = assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", Hashing.sha1("abc".byteInputStream()))

    @Test
    fun sha1OfInputLongerThanOneBuffer() {
        val bytes = ByteArray(Hashing.BUFFER_SIZE * 3 + 7) { (it % 251).toByte() }
        val expected = MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }
        assertEquals(expected, Hashing.sha1(ByteArrayInputStream(bytes)))
    }
}
