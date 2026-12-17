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
import java.nio.ByteBuffer
import java.nio.ByteOrder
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

    /**
     * A solid 7z written byte by byte, with each file's CRC32 in the header the way 7-Zip writes it (SevenZOutputFile
     * leaves them where SevenZFile doesn't report them). The data is stored as is; [lzma2DictionaryProperty] only
     * labels it LZMA2 with that dictionary, so nothing can decode it and only the header can be read.
     */
    fun solidSevenZip(
        entries: List<Pair<String, ByteArray>>,
        lzma2DictionaryProperty: Int? = null,
    ): ByteArray {
        val packed = entries.fold(ByteArray(0)) { all, (_, bytes) -> all + bytes }
        val header = SevenZHeader()
        header.bytes(K_HEADER, K_MAIN_STREAMS_INFO, K_PACK_INFO).number(0).number(1)
        header.bytes(K_SIZE).number(packed.size.toLong()).bytes(K_END)
        header
            .bytes(K_UNPACK_INFO, K_FOLDER)
            .number(1)
            .bytes(0)
            .number(1)
        if (lzma2DictionaryProperty == null) {
            header.bytes(0x01, 0x00)
        } else {
            header.bytes(0x21, 0x21).number(1).bytes(lzma2DictionaryProperty)
        }
        header.bytes(K_CODERS_UNPACK_SIZE).number(packed.size.toLong()).bytes(K_END)
        header.bytes(K_SUBSTREAMS_INFO, K_NUM_UNPACK_STREAM).number(entries.size.toLong()).bytes(K_SIZE)
        entries.dropLast(1).forEach { (_, bytes) -> header.number(bytes.size.toLong()) }
        header.bytes(K_CRC, 1)
        entries.forEach { (_, bytes) -> header.uint32(crc32(bytes)) }
        header.bytes(K_END, K_END, K_FILES_INFO).number(entries.size.toLong())
        val names = entries.fold(ByteArray(0)) { all, (name, _) -> all + "$name\u0000".toByteArray(Charsets.UTF_16LE) }
        header
            .bytes(K_NAME)
            .number(names.size + 1L)
            .bytes(0)
            .raw(names)
            .bytes(K_END, K_END)
        val headerBytes = header.out.toByteArray()
        val start =
            ByteBuffer
                .allocate(START_HEADER_SIZE)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putLong(packed.size.toLong())
                .putLong(headerBytes.size.toLong())
                .putInt(crc32(headerBytes).toInt())
                .array()
        val signature =
            ByteBuffer
                .allocate(SIGNATURE_SIZE)
                .order(ByteOrder.LITTLE_ENDIAN)
                .put(byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte(), 0x27, 0x1C, 0, 4))
                .putInt(crc32(start).toInt())
                .put(start)
                .array()
        return signature + packed + headerBytes
    }

    private class SevenZHeader {
        val out = ByteArrayOutputStream()

        fun bytes(vararg values: Int) = apply { values.forEach { out.write(it) } }

        fun raw(values: ByteArray) = apply { out.write(values) }

        fun uint32(value: Long) = apply { for (i in 0 until 4) out.write((value ushr (8 * i)).toInt() and 0xFF) }

        /** 7z's variable-length number: leading one bits in the first byte count the bytes that follow. */
        fun number(value: Long) =
            apply {
                var first = 0
                var mask = 0x80
                var extra = 0
                while (extra < 8 && value >= 1L shl (7 * (extra + 1))) {
                    first = first or mask
                    mask = mask ushr 1
                    extra++
                }
                if (extra < 8) first = first or (value ushr (8 * extra)).toInt()
                out.write(first)
                for (i in 0 until extra) out.write((value ushr (8 * i)).toInt() and 0xFF)
            }
    }

    private fun crc32(bytes: ByteArray) = CRC32().apply { update(bytes) }.value

    private const val SIGNATURE_SIZE = 32
    private const val START_HEADER_SIZE = 20
    private const val K_END = 0x00
    private const val K_HEADER = 0x01
    private const val K_MAIN_STREAMS_INFO = 0x04
    private const val K_FILES_INFO = 0x05
    private const val K_PACK_INFO = 0x06
    private const val K_UNPACK_INFO = 0x07
    private const val K_SUBSTREAMS_INFO = 0x08
    private const val K_SIZE = 0x09
    private const val K_CRC = 0x0A
    private const val K_FOLDER = 0x0B
    private const val K_CODERS_UNPACK_SIZE = 0x0C
    private const val K_NUM_UNPACK_STREAM = 0x0D
    private const val K_NAME = 0x11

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
