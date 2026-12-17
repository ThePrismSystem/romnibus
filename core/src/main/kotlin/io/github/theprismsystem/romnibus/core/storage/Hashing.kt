package io.github.theprismsystem.romnibus.core.storage

import java.io.InputStream
import java.security.MessageDigest

object Hashing {
    const val BUFFER_SIZE: Int = 65_536

    /** Lowercase hex SHA-1 of everything left in [input]. Leaves the stream open. */
    fun sha1(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-1")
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
