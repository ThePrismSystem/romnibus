package io.github.theprismsystem.romnibus.core.hash

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A copier or emulator header that No-Intro DATs leave out, and how long it is. */
@Serializable
enum class HeaderRule(
    val bytes: Int,
) {
    /** A 512-byte copier header, known only by the size: 512 over a multiple of 1024. */
    @SerialName("copier_512")
    COPIER_512(512) {
        override fun present(
            prefix: ByteArray,
            size: Long,
        ) = size % COPIER_UNIT == bytes.toLong()
    },

    @SerialName("ines")
    INES(16) {
        override fun present(
            prefix: ByteArray,
            size: Long,
        ) = prefix.startsWith("NES\u001a")
    },

    @SerialName("fwnes")
    FWNES(16) {
        override fun present(
            prefix: ByteArray,
            size: Long,
        ) = prefix.startsWith("FDS\u001a")
    },

    @SerialName("a78")
    A78(128) {
        override fun present(
            prefix: ByteArray,
            size: Long,
        ) = prefix.startsWith("ATARI7800", at = 1)
    },

    @SerialName("lynx")
    LYNX(64) {
        override fun present(
            prefix: ByteArray,
            size: Long,
        ) = prefix.startsWith("LYNX")
    },
    ;

    protected abstract fun present(
        prefix: ByteArray,
        size: Long,
    ): Boolean

    /** The header's length when [prefix], the file's first bytes, shows one and the file is longer than it. */
    fun headerLength(
        prefix: ByteArray,
        size: Long,
    ): Int? = bytes.takeIf { present(prefix, size) && size > bytes }

    // Internal, not private: the serialization plugin adds serializer() to it.
    internal companion object {
        const val COPIER_UNIT = 1024L

        fun ByteArray.startsWith(
            magic: String,
            at: Int = 0,
        ): Boolean {
            val expected = magic.toByteArray(Charsets.ISO_8859_1)
            return size >= at + expected.size && expected.indices.all { this[at + it] == expected[it] }
        }
    }
}
