package io.github.theprismsystem.romnibus.core.hash

import io.github.theprismsystem.romnibus.core.disc.ChdHeaders
import io.github.theprismsystem.romnibus.core.storage.NotFoundException
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.IOException
import java.io.InputStream
import java.nio.channels.SeekableByteChannel

/** Hashes one raw file or archive through [storage]. A file that can't be read gets an error, not an exception. */
class FileHasher(
    private val storage: Storage,
) {
    fun hash(
        ref: Ref,
        name: String,
        rules: HashRules,
        mode: HashMode,
    ): HashedFile {
        val container = containerOf(name)
        if (mode == HashMode.NONE) return HashedFile(name, container, emptyList(), null)
        return try {
            HashedFile(name, container, entries(ref, name, container, rules, mode), null)
        } catch (e: Exception) {
            HashedFile(name, container, emptyList(), e.message ?: e.javaClass.name)
        }
    }

    private fun entries(
        ref: Ref,
        name: String,
        container: Container,
        rules: HashRules,
        mode: HashMode,
    ): List<EntryHash> =
        when (container) {
            Container.RAW -> if (mode == HashMode.CRC_ONLY) emptyList() else listOf(raw(ref, name, rules))
            Container.ZIP -> storage.openChannel(ref).use { zip(it, rules, mode) }
            Container.SEVEN_ZIP -> storage.openChannel(ref).use { sevenZip(it, rules, mode) }
            Container.CHD -> listOf(chd(ref, name))
        }

    private fun raw(
        ref: Ref,
        name: String,
        rules: HashRules,
    ): EntryHash {
        val size = storage.stat(ref)?.size ?: throw NotFoundException(name)
        return storage.openRead(ref).use { RomHasher.hash(name, it, size, rules) }
    }

    /** A CHD's one entry: the image's logical size and raw SHA-1, from the header, with no CRC32 or MD5. */
    private fun chd(
        ref: Ref,
        name: String,
    ): EntryHash {
        val header = storage.openRead(ref).use { ChdHeaders.read(it) } ?: throw IOException("Not a CHD file")
        return EntryHash(name, header.logicalBytes, null, sha1 = header.rawSha1)
    }

    /** Old zips name entries in CP437 without the UTF-8 flag; entries with the flag still read as UTF-8. */
    private fun zip(
        channel: SeekableByteChannel,
        rules: HashRules,
        mode: HashMode,
    ): List<EntryHash> =
        ZipFile.builder().setSeekableByteChannel(channel).setCharset(CP437).get().use { zip ->
            zip.entries.toList().filterNot { it.isDirectory }.map { entry ->
                if (mode == HashMode.FULL && rules.needsBytes) {
                    zip.getInputStream(entry).use { RomHasher.hash(entry.name, it, entry.size, rules) }
                } else {
                    EntryHash(entry.name, entry.size, crc(entry.crc))
                }
            }
        }

    /**
     * Takes the CRC32s from the 7z header unless the platform needs the bytes or an entry has none, so usually no
     * decoder is built. Decoders get at most half the heap: a bigger dictionary, such as 7-Zip's 1.5 GiB for large
     * discs, makes the file an error instead of running the app out of memory.
     */
    private fun sevenZip(
        channel: SeekableByteChannel,
        rules: HashRules,
        mode: HashMode,
    ): List<EntryHash> =
        SevenZFile
            .builder()
            .setSeekableByteChannel(channel)
            .setMaxMemoryLimitKiB(decoderLimitKiB())
            .get()
            .use { archive ->
                val files = archive.entries.filterNot { it.isDirectory }
                val needsBytes = mode == HashMode.FULL && rules.needsBytes
                if (!needsBytes && files.all { it.hasCrc || !it.hasStream() }) {
                    // An entry without a stream is empty, and its CRC stays 0, the CRC32 of no bytes.
                    files.map { EntryHash(it.name, it.size, crc(it.crcValue)) }
                } else {
                    generateSequence { archive.nextEntry }
                        .filterNot { it.isDirectory }
                        .map { decoded(archive, it, rules, mode) }
                        .toList()
                }
            }

    private fun decoded(
        archive: SevenZFile,
        entry: SevenZArchiveEntry,
        rules: HashRules,
        mode: HashMode,
    ): EntryHash {
        val hashed = RomHasher.hash(entry.name, CurrentEntry(archive), entry.size, rules)
        return if (mode == HashMode.CRC_ONLY) EntryHash(hashed.name, hashed.size, hashed.crc32) else hashed
    }

    /** The bytes of the 7z entry the archive is on. */
    private class CurrentEntry(
        private val archive: SevenZFile,
    ) : InputStream() {
        override fun read(): Int = archive.read()

        override fun read(
            b: ByteArray,
            off: Int,
            len: Int,
        ): Int = archive.read(b, off, len)
    }

    private companion object {
        const val CP437 = "IBM437"

        const val KIB = 1024

        fun crc(value: Long): String = "%08x".format(value)

        fun decoderLimitKiB(): Int =
            (Runtime.getRuntime().maxMemory() / 2 / KIB).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }
}
