package io.github.theprismsystem.romnibus.core.hash

/** How a file holds its data. A CHD is hashed from its header alone. */
enum class Container { RAW, ZIP, SEVEN_ZIP, CHD }

/** How much of a file to hash: everything, only what a CRC32 match needs (arcade sets), or nothing (Switch). */
enum class HashMode { FULL, CRC_ONLY, NONE }

fun containerOf(fileName: String): Container =
    when (fileName.substringAfterLast('.', "").lowercase()) {
        "zip" -> Container.ZIP
        "7z" -> Container.SEVEN_ZIP
        "chd" -> Container.CHD
        else -> Container.RAW
    }

/** A file's hashes: one entry for a raw file, one per file in an archive. A file that can't be read has an error. */
data class HashedFile(
    val name: String,
    val container: Container,
    val entries: List<EntryHash>,
    val error: String?,
) {
    /** The largest entry, which stands for the whole file when it's identified. */
    val mainEntry: EntryHash? get() = entries.maxByOrNull { it.size }
}
