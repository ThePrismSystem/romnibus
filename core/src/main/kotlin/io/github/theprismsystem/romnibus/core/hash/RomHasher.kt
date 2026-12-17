package io.github.theprismsystem.romnibus.core.hash

import io.github.theprismsystem.romnibus.core.storage.Hashing
import java.io.InputStream

/** What a platform needs beyond plain hashes: its header rule, N64 byte orders, or the Game Boy CGB flag. */
data class HashRules(
    val header: HeaderRule? = null,
    val n64: Boolean = false,
    val gb: Boolean = false,
) {
    /** Whether hashing needs the ROM's bytes, so a CRC32 from an archive's directory isn't enough. */
    val needsBytes: Boolean get() = header != null || n64 || gb
}

object RomHasher {
    /** How much of the start of a ROM decides its header, byte order and CGB flag. */
    const val PREFIX_BYTES = 0x200
    private const val CGB_FLAG_OFFSET = 0x143
    private const val GB_HEADER_END = 0x150
    private const val BYTE_MASK = 0xFF

    /**
     * Hashes everything left in [input] in one pass, through a fixed buffer. [size] is the length the caller
     * expects, which header rules that go by size need before the end; the result's size counts the bytes read.
     */
    fun hash(
        name: String,
        input: InputStream,
        size: Long,
        rules: HashRules,
    ): EntryHash {
        val buffer = ByteArray(Hashing.BUFFER_SIZE)
        val prefix = buffer.copyOf(input.readUpTo(buffer, PREFIX_BYTES))
        val headerLength = rules.header?.headerLength(prefix, size)
        val order = if (rules.n64) detectN64Order(prefix)?.takeIf { it != N64Order.Z64 } else null
        val alt =
            when {
                headerLength != null -> AltFeed(AltKind.Headerless(rules.header), headerLength, N64Order.Z64)
                order != null -> AltFeed(AltKind.N64Normalized, 0, order)
                else -> null
            }
        val main = MultiHasher()
        var total = 0L
        var read = prefix.size
        while (read >= 0) {
            main.update(buffer, 0, read)
            alt?.update(buffer, read)
            total += read
            read = input.read(buffer)
        }
        // The header was decided on the size the caller expected; a file cut short may no longer have one.
        val headerHolds = headerLength == null || rules.header.headerLength(prefix, total) == headerLength
        val hashes = main.finish()
        return EntryHash(
            name = name,
            size = total,
            crc32 = hashes.crc32,
            md5 = hashes.md5,
            sha1 = hashes.sha1,
            alt = alt?.takeIf { headerHolds }?.finish(),
            cgbFlag =
                prefix.takeIf { rules.gb && it.size > GB_HEADER_END }?.let {
                    it[CGB_FLAG_OFFSET].toInt() and
                        BYTE_MASK
                },
        )
    }

    private fun InputStream.readUpTo(
        buffer: ByteArray,
        length: Int,
    ): Int {
        var filled = 0
        while (filled < length) {
            val read = read(buffer, filled, length - filled)
            if (read < 0) break
            filled += read
        }
        return filled
    }

    /**
     * Hashes the bytes a DAT describes: everything after [skip] bytes, with each group of [order]'s size reversed.
     * A group cut by the end of a read waits for the next; bytes that never fill a group pass through unchanged.
     */
    private class AltFeed(
        private val kind: AltKind,
        private val skip: Int,
        private val order: N64Order,
    ) {
        private val hasher = MultiHasher()
        private val work = ByteArray(Hashing.BUFFER_SIZE + order.group)
        private var pending = 0
        private var skipped = 0
        private var size = 0L

        fun update(
            bytes: ByteArray,
            length: Int,
        ) {
            val drop = minOf(skip - skipped, length)
            skipped += drop
            val count = length - drop
            size += count
            bytes.copyInto(work, pending, drop, length)
            val available = pending + count
            val whole = available - available % order.group
            if (order.group > 1) {
                for (start in 0 until whole step order.group) work.reverse(start, start + order.group)
            }
            hasher.update(work, 0, whole)
            work.copyInto(work, 0, whole, available)
            pending = available - whole
        }

        fun finish(): AltHashes {
            hasher.update(work, 0, pending)
            return AltHashes(kind, size, hasher.finish())
        }
    }
}
