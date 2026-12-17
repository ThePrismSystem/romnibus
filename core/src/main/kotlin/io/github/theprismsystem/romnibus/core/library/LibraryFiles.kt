package io.github.theprismsystem.romnibus.core.library

import io.github.theprismsystem.romnibus.core.db.Library_file
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.hash.EntryHash
import io.github.theprismsystem.romnibus.core.storage.Ref
import kotlinx.serialization.builtins.ListSerializer

/** The files scans found. A file keeps its row, and so its identity, while it stays at one place or is relocated. */
class LibraryFiles internal constructor(
    db: RomnibusDatabase,
) {
    private val queries = db.libraryQueries

    fun at(
        rootId: Long,
        folder: String,
        relPath: String,
    ): LibraryFile? = queries.fileAt(rootId, folder, relPath).executeAsOneOrNull()?.toFile()

    /** The file whose file system key is [fileKey], which a move or rename keeps. */
    fun byKey(fileKey: String): LibraryFile? = queries.fileByKey(fileKey).executeAsOneOrNull()?.toFile()

    fun all(): List<LibraryFile> = queries.allFiles().executeAsList().map { it.toFile() }

    fun inFolder(
        rootId: Long,
        folder: String,
    ): List<LibraryFile> = queries.filesIn(rootId, folder).executeAsList().map { it.toFile() }

    /** Stores [record] as seen by scan [scanId], updating the row already at its place, and gives the row's id. */
    fun save(
        record: FileRecord,
        scanId: Long,
    ): Long =
        queries.transactionWithResult {
            queries.bumpRevision()
            val json = LibraryJson.encodeToString(ENTRIES, record.entries)
            val existing = queries.fileAt(record.rootId, record.folder, record.relPath).executeAsOneOrNull()
            if (existing == null) {
                with(record) {
                    queries.insertFile(
                        rootId,
                        folder,
                        platform,
                        relPath,
                        ref.id,
                        size,
                        modified,
                        fileKey,
                        kind,
                        container,
                        fingerprint,
                        json,
                        sample,
                        error,
                        scanId,
                    )
                }
                queries.lastInsertRowId().executeAsOne()
            } else {
                with(record) {
                    queries.updateFile(
                        platform,
                        ref.id,
                        size,
                        modified,
                        fileKey,
                        kind,
                        container,
                        fingerprint,
                        json,
                        sample,
                        error,
                        scanId,
                        existing.id,
                    )
                }
                existing.id
            }
        }

    fun seen(
        id: Long,
        scanId: Long,
    ) = queries.seen(scanId, id)

    /** Notes that reading row [id]'s file failed, so the next scan reads it again. */
    fun fail(
        id: Long,
        error: String,
    ) = queries.fail(error, id)

    /** Moves row [id] to [place], keeping its hashes and identity. */
    fun relocate(
        id: Long,
        place: FilePlace,
        scanId: Long,
    ) = queries.transaction {
        queries.bumpRevision()
        with(place) { queries.relocate(rootId, folder, platform, relPath, ref.id, scanId, id) }
    }

    /** Makes [trackId] a TRACK of the sheet [discId], or a ROM again when [discId] is null. */
    fun setDisc(
        trackId: Long,
        discId: Long?,
    ) = queries.transaction {
        queries.bumpRevision()
        queries.setDisc(discId, if (discId == null) FileKind.ROM else FileKind.TRACK, trackId)
    }

    fun populated(): List<PopulatedFolder> =
        queries
            .populated { rootId, folder, platform, files -> PopulatedFolder(rootId, folder, platform, files.toInt()) }
            .executeAsList()
}

private val ENTRIES = ListSerializer(EntryHash.serializer())

internal fun Library_file.toFile() =
    LibraryFile(
        id,
        root_id,
        folder,
        platform,
        rel_path,
        Ref(ref),
        size,
        modified,
        file_key,
        kind,
        container,
        fingerprint,
        LibraryJson.decodeFromString(ENTRIES, entries),
        error,
        disc_id,
        sample,
    )
