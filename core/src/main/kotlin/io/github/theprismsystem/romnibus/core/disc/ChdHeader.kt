package io.github.theprismsystem.romnibus.core.disc

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * What a CHD's header says about the image inside. [rawSha1] is the SHA-1 of the uncompressed data. For a DVD or
 * hard disk image (chdman createdvd or createhd) that is the image file's own SHA-1, which a DAT lists. A CD image
 * (createcd) stores 2448-byte frames, with subcode and padding, so its raw SHA-1 matches no Redump track. [sha1] also
 * covers the metadata, and version 3 headers don't have it.
 */
data class ChdHeader(
    val version: Int,
    val logicalBytes: Long,
    val rawSha1: String,
    val sha1: String?,
    val parentSha1: String?,
)

/** Reads CHD headers, laid out as MAME's chd.cpp writes them. All fields are big-endian. */
object ChdHeaders {
    private val TAG = "MComprHD".toByteArray(Charsets.US_ASCII)
    private const val VERSION_OFFSET = 12
    private const val SHA1_BYTES = 20
    private const val LONGEST = 124

    /** Where each header version keeps its fields, and how long the header is. */
    private enum class Layout(
        val version: Int,
        val length: Int,
        val logicalBytes: Int,
        val rawSha1: Int,
        val sha1: Int?,
        val parentSha1: Int,
    ) {
        V3(version = 3, length = 120, logicalBytes = 28, rawSha1 = 80, sha1 = null, parentSha1 = 100),
        V4(version = 4, length = 108, logicalBytes = 28, rawSha1 = 88, sha1 = 48, parentSha1 = 68),
        V5(version = 5, length = 124, logicalBytes = 32, rawSha1 = 64, sha1 = 84, parentSha1 = 104),
    }

    /** The header at the start of [input], or null when it isn't a CHD of version 3 to 5 or the header is cut short. */
    fun read(input: InputStream): ChdHeader? {
        val bytes = ByteArray(LONGEST)
        var count = 0
        while (count < bytes.size) {
            val read = input.read(bytes, count, bytes.size - count)
            if (read < 0) break
            count += read
        }
        val tagged = count > VERSION_OFFSET && bytes.copyOf(TAG.size).contentEquals(TAG)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        val version = if (tagged) buffer.getInt(VERSION_OFFSET) else 0
        val layout = Layout.entries.firstOrNull { it.version == version && count >= it.length }
        return layout?.let {
            ChdHeader(
                version = version,
                logicalBytes = buffer.getLong(it.logicalBytes),
                rawSha1 = hex(bytes, it.rawSha1),
                sha1 = it.sha1?.let { offset -> hex(bytes, offset) },
                parentSha1 = hex(bytes, it.parentSha1).takeUnless { sha1 -> sha1.all { c -> c == '0' } },
            )
        }
    }

    private fun hex(
        bytes: ByteArray,
        offset: Int,
    ) = bytes.copyOfRange(offset, offset + SHA1_BYTES).joinToString("") { "%02x".format(it) }
}
