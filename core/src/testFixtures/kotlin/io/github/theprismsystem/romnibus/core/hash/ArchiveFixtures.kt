package io.github.theprismsystem.romnibus.core.hash

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipMethod
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.apache.commons.compress.compressors.zstandard.ZstdCompressorOutputStream
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry

/** Builds archives in memory for tests. An entry whose name ends in `/` is a directory. */
object ArchiveFixtures {
    fun zip(
        entries: List<Pair<String, ByteArray>>,
        method: Int = ZipEntry.DEFLATED,
        utf8Flag: Boolean = true,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        ZipArchiveOutputStream(out).use { zip ->
            if (!utf8Flag) {
                zip.setEncoding("IBM437")
                zip.setUseLanguageEncodingFlag(false)
                zip.setCreateUnicodeExtraFields(ZipArchiveOutputStream.UnicodeExtraFieldPolicy.NEVER)
            }
            for ((name, bytes) in entries) {
                val entry = ZipArchiveEntry(name)
                when {
                    entry.isDirectory -> {
                        zip.putArchiveEntry(entry)
                        zip.closeArchiveEntry()
                    }
                    method == ZipEntry.DEFLATED || method == ZipEntry.STORED -> {
                        entry.method = method
                        entry.size = bytes.size.toLong()
                        entry.crc = CRC32().apply { update(bytes) }.value
                        zip.putArchiveEntry(entry)
                        zip.write(bytes)
                        zip.closeArchiveEntry()
                    }
                    else -> {
                        val compressed = compress(method, bytes)
                        entry.method = method
                        entry.size = bytes.size.toLong()
                        entry.compressedSize = compressed.size.toLong()
                        entry.crc = CRC32().apply { update(bytes) }.value
                        zip.addRawArchiveEntry(entry, ByteArrayInputStream(compressed))
                    }
                }
            }
        }
        return out.toByteArray()
    }

    fun sevenZip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val channel = SeekableInMemoryByteChannel()
        SevenZOutputFile(channel).use { sevenZ ->
            for ((name, bytes) in entries) {
                val entry =
                    SevenZArchiveEntry().apply {
                        this.name = name.removeSuffix("/")
                        isDirectory = name.endsWith("/")
                    }
                sevenZ.putArchiveEntry(entry)
                if (!entry.isDirectory) sevenZ.write(bytes)
                sevenZ.closeArchiveEntry()
            }
        }
        return channel.array().copyOf(channel.size().toInt())
    }

    private fun compress(
        method: Int,
        bytes: ByteArray,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        val stream: OutputStream =
            when (method) {
                ZipMethod.ZSTD.code -> ZstdCompressorOutputStream(out)
                ZipMethod.BZIP2.code -> BZip2CompressorOutputStream(out)
                else -> error("no compressor for zip method $method")
            }
        stream.use { it.write(bytes) }
        return out.toByteArray()
    }
}
