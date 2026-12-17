package io.github.theprismsystem.romnibus.core.library

import io.github.theprismsystem.romnibus.core.hash.Container
import io.github.theprismsystem.romnibus.core.hash.EntryHash
import io.github.theprismsystem.romnibus.core.hash.HashedFile
import io.github.theprismsystem.romnibus.core.storage.Ref

/** What a file in a platform folder is to the library. A TRACK belongs to the DISC_SHEET that names it. */
enum class FileKind { ROM, DISC_SHEET, TRACK, PLAYLIST, GAME_FOLDER }

data class LibraryRoot(
    val id: Long,
    val ref: Ref,
    val volume: String,
)

/**
 * Where a file is: under root [rootId], in the platform folder named [folder] on disk, whose ES-DE name is
 * [platform], at [relPath] (components joined with `/`).
 */
data class FilePlace(
    val rootId: Long,
    val folder: String,
    val platform: String,
    val relPath: String,
    val ref: Ref,
)

/** What a scan writes for one file: where it is, what it looked like, how it was hashed and its hashes. */
data class FileRecord(
    val rootId: Long,
    val folder: String,
    val platform: String,
    val relPath: String,
    val ref: Ref,
    val size: Long,
    val modified: Long,
    val fileKey: String?,
    val kind: FileKind,
    val container: Container,
    val fingerprint: String,
    val entries: List<EntryHash>,
    val error: String?,
    /** A CRC32 of the file's first and last bytes, or null when it wasn't read. */
    val sample: String? = null,
)

/** A file in the library. [discId] is the sheet a TRACK belongs to. */
data class LibraryFile(
    val id: Long,
    val rootId: Long,
    val folder: String,
    val platform: String,
    val relPath: String,
    val ref: Ref,
    val size: Long,
    val modified: Long,
    val fileKey: String?,
    val kind: FileKind,
    val container: Container,
    val fingerprint: String,
    val entries: List<EntryHash>,
    val error: String?,
    val discId: Long?,
    val sample: String?,
) {
    fun hashed(): HashedFile = HashedFile(relPath.substringAfterLast('/'), container, entries, error)
}

/** The last scan of one platform folder; [complete] is false when part of it couldn't be listed. */
data class FolderScan(
    val scanId: Long,
    val files: Int,
    val complete: Boolean,
    val error: String?,
)

/** A platform folder holding [files] games: ROMs, disc sheets and game folders. */
data class PopulatedFolder(
    val rootId: Long,
    val folder: String,
    val platform: String,
    val files: Int,
)
