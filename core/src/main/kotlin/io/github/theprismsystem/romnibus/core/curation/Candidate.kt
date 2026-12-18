package io.github.theprismsystem.romnibus.core.curation

import io.github.theprismsystem.romnibus.core.hash.EntryHash
import io.github.theprismsystem.romnibus.core.identify.Identity
import io.github.theprismsystem.romnibus.core.library.FileKind

/** What a file holds, as DATs hash it: the CRC32 and size of its bytes with any header left out. */
data class ContentKey(
    val crc32: String,
    val size: Long,
)

/**
 * A file 1G1R can keep or leave out: where it is, which [pool] of platforms it competes in, what it holds, and what it
 * was identified as, or null before it was.
 */
data class Candidate(
    val fileId: Long,
    val pool: String,
    val folder: String,
    val platform: String,
    val relPath: String,
    val kind: FileKind,
    val size: Long,
    val content: ContentKey?,
    val identity: Identity?,
)

/**
 * The content key of a file whose largest entry is [main]: its headerless or byte-swapped CRC and size when it has
 * them, else its own. An empty or unhashed entry has none, so broken files never group by content.
 */
internal fun contentKey(main: EntryHash?): ContentKey? {
    val alt = main?.alt
    val crc32 = if (alt == null) main?.crc32 else alt.hashes.crc32
    val size = alt?.size ?: main?.size ?: 0
    return if (crc32 != null && size > 0) ContentKey(crc32, size) else null
}
