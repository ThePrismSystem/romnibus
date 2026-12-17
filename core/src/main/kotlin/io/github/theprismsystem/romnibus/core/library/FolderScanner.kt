package io.github.theprismsystem.romnibus.core.library

import io.github.theprismsystem.romnibus.core.disc.SheetResolver
import io.github.theprismsystem.romnibus.core.hash.FileHasher
import io.github.theprismsystem.romnibus.core.hash.HashMode
import io.github.theprismsystem.romnibus.core.hash.HashedFile
import io.github.theprismsystem.romnibus.core.hash.containerOf
import io.github.theprismsystem.romnibus.core.jobs.ScanFolderStep
import io.github.theprismsystem.romnibus.core.platform.PlatformKind
import io.github.theprismsystem.romnibus.core.platform.PlatformMap
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import io.github.theprismsystem.romnibus.core.storage.StorageException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.util.Locale

/** The folder a step scans, with its platform. */
internal data class ScanTarget(
    val step: ScanFolderStep,
    val platform: PlatformMap,
)

/**
 * One run of a folder step. Each file the walk finds keeps its stored hashes when its size, modification time and
 * hash fingerprint are unchanged; a file found by its file key where a row's file used to be takes that row; anything
 * else is hashed. Disc sheets are read again only when something in the folder changed or its last walk never finished.
 */
internal class FolderScanner(
    private val storage: Storage,
    private val library: LibraryStore,
    private val walker: LibraryWalker,
    private val hasher: FileHasher,
    target: ScanTarget,
) {
    private val step = target.step
    private val platform = target.platform
    private val mode = HashPlan.mode(platform)
    private val fingerprint = HashPlan.fingerprint(mode, platform.hashRules)
    private val resolver = SheetResolver(storage)

    suspend fun scan() {
        val walk = walk()
        // A row seen after the folder's last finished walk means a step stopped partway, maybe before linking tracks.
        val unfinished =
            library.scans.lastSeen(step.rootId, step.folder) >
                (library.scans.folder(step.rootId, step.folder)?.scanId ?: 0)
        val seen = mutableMapOf<String, Long>()
        var changed = false
        for (candidate in walk.candidates) {
            currentCoroutineContext().ensureActive()
            val (id, touched) = take(candidate)
            seen[candidate.ref.id] = id
            changed = changed || touched
        }
        val rows = library.files.inFolder(step.rootId, step.folder)
        val seenIds = seen.values.toSet()
        if (changed || unfinished || rows.any { it.id !in seenIds }) linkTracks(walk, seen, rows)
        val error = walk.errors.joinToString("\n").ifEmpty { null }
        library.scans.finishFolder(step.rootId, step.folder, step.scanId, walk.complete, error)
    }

    // A root that's gone, such as an SD card taken out, is told apart from a deleted folder: only the second prunes.
    // The root is checked again after the walk, since a provider may list a folder on a card pulled meanwhile as empty.
    private fun walk(): FolderWalk =
        try {
            if (storage.stat(step.root) == null) {
                FolderWalk(emptyList(), listOf(UNREACHABLE))
            } else {
                // By exact name: shared storage and FAT cards find a name in any case, so after a folder is renamed in
                // case only, a lookup by the old name would walk the same files again under it.
                val folder = storage.list(step.root).firstOrNull { it.isDirectory && it.name == step.folder }
                val walk =
                    folder?.let { walker.walk(PlatformFolder(step.folder, it.ref, platform)) }
                        ?: FolderWalk(emptyList(), emptyList())
                if (storage.stat(step.root) == null) walk.copy(errors = walk.errors + UNREACHABLE) else walk
            }
        } catch (e: IOException) {
            FolderWalk(emptyList(), listOf("$UNREACHABLE: ${e.message}"))
        }

    /** Stores [candidate] as seen, and says whether its row is new or changed. */
    private fun take(candidate: Candidate): Taken {
        val existing = library.files.at(step.rootId, step.folder, candidate.relPath)
        val moved = if (existing == null) movedHere(candidate) else null
        return when {
            existing != null && unchanged(existing, candidate) -> {
                library.files.seen(existing.id, step.scanId)
                Taken(existing.id, changed = false)
            }
            moved != null -> {
                val place = FilePlace(step.rootId, step.folder, platform.folder, candidate.relPath, candidate.ref)
                library.files.relocate(moved.id, place, step.scanId)
                Taken(moved.id, changed = true)
            }
            else -> Taken(library.files.save(record(candidate), step.scanId), changed = true)
        }
    }

    private fun unchanged(
        row: LibraryFile,
        candidate: Candidate,
    ) = row.error == null && sameFile(row, candidate) && (row.kind == FileKind.GAME_FOLDER) == candidate.isDirectory

    private fun sameFile(
        row: LibraryFile,
        candidate: Candidate,
    ) = row.size == candidate.size && row.modified == candidate.modified && row.fingerprint == fingerprint

    // A move or rename keeps the file key, size and modification time. The row's own file must be gone, or this is a
    // second link to the same file, and the bytes sampled when it was hashed must match, since a key can be reused.
    private fun movedHere(candidate: Candidate): LibraryFile? =
        candidate.fileKey
            ?.let(library.files::byKey)
            ?.takeIf { it.sample != null && sameFile(it, candidate) }
            // A row moves only as what it is: a cue moved into a disc platform is read again, as a sheet.
            ?.takeIf { it.kind == kindOf(candidate) || it.kind == FileKind.TRACK && kindOf(candidate) == FileKind.ROM }
            ?.takeIf {
                storage.stat(it.ref) == null &&
                    FileSample.of(storage, candidate.ref, candidate.size) == it.sample
            }

    private fun record(candidate: Candidate): FileRecord {
        val kind = kindOf(candidate)
        val name = candidate.relPath.substringAfterLast('/')
        val hashed =
            if (kind == FileKind.GAME_FOLDER || kind == FileKind.PLAYLIST) {
                HashedFile(name, containerOf(name), emptyList(), null)
            } else {
                hasher.hash(candidate.ref, name, platform.hashRules, mode)
            }
        // Only hashed files are worth keeping through a move, so only they get a sample.
        val sample =
            if (kind != FileKind.GAME_FOLDER && kind != FileKind.PLAYLIST && mode != HashMode.NONE) {
                FileSample.of(storage, candidate.ref, candidate.size)
            } else {
                null
            }
        return FileRecord(
            step.rootId,
            step.folder,
            platform.folder,
            candidate.relPath,
            candidate.ref,
            candidate.size,
            candidate.modified,
            candidate.fileKey,
            kind,
            hashed.container,
            fingerprint,
            hashed.entries,
            hashed.error,
            sample,
        )
    }

    private fun kindOf(candidate: Candidate): FileKind {
        val name = candidate.relPath.lowercase(Locale.ROOT)
        return when {
            candidate.isDirectory -> FileKind.GAME_FOLDER
            name.endsWith(".m3u") -> FileKind.PLAYLIST
            platform.kind == PlatformKind.DISC && SHEETS.any(name::endsWith) -> FileKind.DISC_SHEET
            else -> FileKind.ROM
        }
    }

    /**
     * Links each track a sheet names to the first sheet naming it, and unlinks tracks no sheet names any more. A sheet
     * that can't be read keeps its tracks, and is marked to be read again next scan.
     */
    private suspend fun linkTracks(
        walk: FolderWalk,
        seen: Map<String, Long>,
        rows: List<LibraryFile>,
    ) {
        val claimed = mutableMapOf<Long, Long>()
        val unread = mutableSetOf<Long>()
        for (sheet in walk.candidates.filter { kindOf(it) == FileKind.DISC_SHEET }) {
            currentCoroutineContext().ensureActive()
            val sheetId = seen.getValue(sheet.ref.id)
            val tracks = readSheet(sheet, sheetId)
            if (tracks == null) unread += sheetId
            tracks
                ?.mapNotNull { seen[it.id] }
                ?.filter { it != sheetId }
                ?.forEach { claimed.putIfAbsent(it, sheetId) }
        }
        val seenIds = seen.values.toSet()
        for (row in rows.filter { it.id in seenIds }) {
            val disc = claimed[row.id] ?: row.discId?.takeIf { it in unread }
            if (disc != row.discId ||
                (disc != null) != (row.kind == FileKind.TRACK)
            ) {
                library.files.setDisc(row.id, disc)
            }
        }
    }

    private fun readSheet(
        sheet: Candidate,
        sheetId: Long,
    ): List<Ref>? =
        try {
            val name = sheet.relPath.substringAfterLast('/')
            if (sheet.size > MAX_SHEET_BYTES) throw StorageException("$name is too large for a disc sheet")
            val bytes = storage.openRead(sheet.ref).use { it.readBytes() }
            resolver.resolve(sheet.dir, name, bytes).tracks.mapNotNull { it.ref }
        } catch (e: IOException) {
            library.files.fail(sheetId, e.message ?: e.javaClass.name)
            null
        }

    private data class Taken(
        val id: Long,
        val changed: Boolean,
    )

    private companion object {
        const val UNREACHABLE = "the library root can't be reached"
        const val MAX_SHEET_BYTES = 1L shl 20
        val SHEETS = listOf(".cue", ".gdi")
    }
}
