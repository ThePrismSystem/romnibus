package io.github.theprismsystem.romnibus.core.library

import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel
import java.util.Locale
import java.util.zip.CRC32

/**
 * A CRC32 of a file's first and last 64 KiB. A file key alone can't prove a file moved, since some file systems hand a
 * deleted file's number to a new one; two files of one size and time rarely share these bytes too.
 */
internal object FileSample {
    private const val SPAN = 64 * 1024

    /** The sample of the [size]-byte file at [ref], or null when it can't be read. */
    fun of(
        storage: Storage,
        ref: Ref,
        size: Long,
    ): String? =
        try {
            storage.openChannel(ref).use { channel ->
                val crc = CRC32()
                val head = minOf(size, SPAN.toLong())
                read(channel, 0, head, crc)
                read(channel, maxOf(head, size - SPAN), size, crc)
                String.format(Locale.ROOT, "%08x", crc.value)
            }
        } catch (_: IOException) {
            null
        }

    private fun read(
        channel: SeekableByteChannel,
        from: Long,
        to: Long,
        crc: CRC32,
    ) {
        channel.position(from)
        val bytes = ByteArray(SPAN)
        var remaining = to - from
        while (remaining > 0) {
            // A fresh wrap rather than clear() and limit(), whose ByteBuffer overloads Android 10 lacks.
            val read = channel.read(ByteBuffer.wrap(bytes, 0, minOf(remaining, SPAN.toLong()).toInt()))
            if (read < 0) break
            crc.update(bytes, 0, read)
            remaining -= read
        }
    }
}
