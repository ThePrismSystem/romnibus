package io.github.theprismsystem.romnibus.core.library

import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.identify.Identity
import io.github.theprismsystem.romnibus.core.identify.MatchKind

/** A file without its hashes, for counting the platform tabs. */
data class FileSummary(
    val platform: String,
    val kind: FileKind,
    val match: MatchKind?,
    val datGame: String?,
    val relPath: String,
)

/** What the library table reads: files and identities a platform at a time, a sheet's tracks, and the tab counts. */
class LibraryReads internal constructor(
    db: RomnibusDatabase,
) {
    private val queries = db.libraryQueries

    fun inPlatforms(platforms: Collection<String>): List<LibraryFile> =
        queries.filesInPlatforms(platforms).executeAsList().map { it.toFile() }

    /** The identities of the files in [platforms], by file id. */
    fun identitiesIn(platforms: Collection<String>): Map<Long, Identity> =
        queries.identitiesInPlatforms(platforms).executeAsList().associate { it.file_id to it.toIdentity() }

    /** The tracks of the sheet [sheetId], by path. */
    fun tracksOf(sheetId: Long): List<LibraryFile> = queries.tracksOf(sheetId).executeAsList().map { it.toFile() }

    fun summaries(): List<FileSummary> = queries.fileSummaries(::FileSummary).executeAsList()
}
