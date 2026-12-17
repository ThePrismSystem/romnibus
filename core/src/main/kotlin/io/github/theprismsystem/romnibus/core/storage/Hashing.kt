package io.github.theprismsystem.romnibus.core.storage

import java.io.InputStream
import java.security.MessageDigest

object Hashing {
    const val BUFFER_SIZE: Int = 65_536

    /** Lowercase hex SHA-1 of everything left in [input]. Leaves the stream open. */
    fun sha1(input: InputStream): String = digest("SHA-1", input)

    /** Lowercase hex SHA-256 of everything left in [input]. Leaves the stream open. */
    fun sha256(input: InputStream): String = digest("SHA-256", input)

    private fun digest(
        algorithm: String,
        input: InputStream,
    ): String {
        val digest = MessageDigest.getInstance(algorithm)
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
