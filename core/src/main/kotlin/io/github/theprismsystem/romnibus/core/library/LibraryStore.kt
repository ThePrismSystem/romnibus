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
    val reads = LibraryReads(db)

    private val queries = db.libraryQueries

    /** A number that moves on whenever a file row is added, changed, moved, linked or deleted. */
    fun revision(): Long = queries.revision().executeAsOneOrNull() ?: 0
}

class LibraryRoots internal constructor(
    db: RomnibusDatabase,
    private val clock: Clock,
) {
    private val queries = db.libraryQueries

    /**
     * Adds the root at [ref], or gives the one already there for the same folder. Throws RootOverlapException when
     * [ref] holds a root or sits inside one, since their files would be scanned twice.
     */
    fun add(
        ref: Ref,
        volume: String,
    ): LibraryRoot =
        queries.transactionWithResult {
            val roots = all()
            roots.firstOrNull { RootOverlap.same(it.ref, ref) } ?: run {
                RootOverlap.of(ref, roots)?.let { throw RootOverlapException(it) }
                queries.insertRoot(ref.id, volume, clock.millis())
                queries.rootByRef(ref.id, ::root).executeAsOne()
            }
        }

    fun all(): List<LibraryRoot> = queries.roots(::root).executeAsList()

    /**
     * Removes the root with its files, their identities and its folder scans. Tracks under other roots that belonged
     * to one of its sheets become plain ROMs.
     */
    fun remove(id: Long) =
        queries.transaction {
            queries.bumpRevision()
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

    /** Records that scan [scanId] identified the library from [inputs]. */
    fun markIdentified(
        scanId: Long,
        inputs: IdentifyInputs,
    ) = queries.markIdentified(clock.millis(), inputs.revision, inputs.dats, scanId)

    /** What the newest identified scan identified the library from, or null when no scan has. */
    fun lastIdentification(): IdentifyInputs? =
        queries.lastIdentification().executeAsOneOrNull()?.let { last ->
            last.identified_revision?.let { IdentifyInputs(it, last.identified_dats.orEmpty()) }
        }

    /** The newest scan whose identify step finished, or null when none has. */
    fun identified(): Long? = queries.identifiedScan().executeAsOneOrNull()

    /**
     * Records that scan [scanId] walked [folder], [complete] when it saw every file there, with the files it saw. Rows
     * it didn't see stay until [prune], so a file moved to a folder walked later can still take its row along.
     */
    fun finishFolder(
        rootId: Long,
        folder: String,
        scanId: Long,
        complete: Boolean,
        error: String?,
    ) = queries.transaction {
        val files = queries.countSeen(rootId, folder, scanId).executeAsOne()
        queries.recordFolderScan(rootId, folder, scanId, files, complete, error)
    }

    /** The newest scan that saw any of [folder]'s rows, or 0 when it has none. */
    fun lastSeen(
        rootId: Long,
        folder: String,
    ): Long = queries.lastSeen(rootId, folder).executeAsOne()

    /**
     * Deletes the rows, and their identities, that neither scan [scanId] nor a newer one saw in folders it walked in
     * full. Folders it
     * walked only in part, or not at all, keep every row. Tracks of a deleted sheet become plain ROMs.
     */
    fun prune(scanId: Long) =
        queries.transaction {
            if (queries.countPruned(scanId).executeAsOne() > 0) queries.bumpRevision()
            queries.unlinkTracksOfPruned(scanId)
            queries.deletePrunedIdentities(scanId)
            queries.deletePruned(scanId)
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
