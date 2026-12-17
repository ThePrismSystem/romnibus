package io.github.theprismsystem.romnibus.core.hash

import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.util.zip.CRC32

/** CRC32, MD5 and SHA-1 as lowercase hex; the CRC32 always has 8 digits. */
@Serializable
data class Hashes(
    val crc32: String,
    val md5: String,
    val sha1: String,
)

/** Computes CRC32, MD5 and SHA-1 over the same bytes in one pass. */
class MultiHasher {
    private val crc = CRC32()
    private val md5 = MessageDigest.getInstance("MD5")
    private val sha1 = MessageDigest.getInstance("SHA-1")

    fun update(
        bytes: ByteArray,
        offset: Int,
        length: Int,
    ) {
        crc.update(bytes, offset, length)
        md5.update(bytes, offset, length)
        sha1.update(bytes, offset, length)
    }

    fun finish(): Hashes = Hashes("%08x".format(crc.value), md5.digest().toHex(), sha1.digest().toHex())

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
