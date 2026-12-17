package io.github.theprismsystem.romnibus.core.library

import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.storage.Ref
import java.time.Clock

/**
 * The library in the database: the roots the user chose, the scans of their platform folders, the files found and
 * what each was identified as. Nothing relies on foreign key cascades: a row's dependents are deleted with it.
 */
class LibraryStore(
    db: RomnibusDatabase,
    clock: Clock,
) {
    val roots = LibraryRoots(db, clock)
    val scans = ScanRecords(db, clock)
    val files = LibraryFiles(db)
    val identities = FileIdentities(db)
}

class LibraryRoots internal constructor(
    db: RomnibusDatabase,
    private val clock: Clock,
) {
    private val queries = db.libraryQueries

    /** Adds the root at [ref], or gives the one already there. */
    fun add(
        ref: Ref,
        volume: String,
    ): LibraryRoot =
        queries.transactionWithResult {
            queries.insertRoot(ref.id, volume, clock.millis())
            queries.rootByRef(ref.id, ::root).executeAsOne()
        }

    fun all(): List<LibraryRoot> = queries.roots(::root).executeAsList()

    /**
     * Removes the root with its files, their identities and its folder scans. Tracks under other roots that belonged
     * to one of its sheets become plain ROMs.
     */
    fun remove(id: Long) =
        queries.transaction {
            queries.unlinkTracksOfRoot(id)
            queries.deleteRootIdentities(id)
            queries.deleteRootFiles(id)
            queries.deleteRootScans(id)
            queries.deleteRoot(id)
        }

    private fun root(
        id: Long,
        ref: String,
        volume: String,
    ) = LibraryRoot(id, Ref(ref), volume)
}

class ScanRecords internal constructor(
    db: RomnibusDatabase,
    private val clock: Clock,
) {
    private val queries = db.libraryQueries

    fun start(): Long =
        queries.transactionWithResult {
            queries.insertScan(clock.millis())
            queries.lastInsertRowId().executeAsOne()
        }

    fun markIdentified(scanId: Long) = queries.markIdentified(clock.millis(), scanId)

    /** The newest scan whose identify step finished, or null when none has. */
    fun identified(): Long? = queries.identifiedScan().executeAsOneOrNull()

    /**
     * Records that scan [scanId] went through [folder]. A [complete] walk saw every file there, so the folder's rows
     * it didn't see are deleted first, and tracks of a deleted sheet become plain ROMs. An incomplete one deletes
     * nothing and keeps the [error].
     */
    fun finishFolder(
        rootId: Long,
        folder: String,
        scanId: Long,
        complete: Boolean,
        error: String?,
    ) = queries.transaction {
        if (complete) {
            queries.unlinkTracksOfUnseen(rootId, folder, scanId)
            queries.deleteUnseenIdentities(rootId, folder, scanId)
            queries.deleteUnseen(rootId, folder, scanId)
        }
        val files = queries.countIn(rootId, folder).executeAsOne()
        queries.recordFolderScan(rootId, folder, scanId, files, complete, error)
    }

    fun folder(
        rootId: Long,
        folder: String,
    ): FolderScan? =
        queries
            .selectFolderScan(rootId, folder) { scanId, files, complete, error ->
                FolderScan(scanId, files.toInt(), complete, error)
            }.executeAsOneOrNull()

    /** The folders under [rootId] that hold files, by name. */
    fun folders(rootId: Long): List<String> = queries.foldersWithFiles(rootId).executeAsList()
}
