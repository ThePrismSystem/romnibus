package io.github.theprismsystem.romnibus.core.view

import io.github.theprismsystem.romnibus.core.identify.Identity
import io.github.theprismsystem.romnibus.core.identify.MatchKind
import io.github.theprismsystem.romnibus.core.library.FileKind
import io.github.theprismsystem.romnibus.core.library.FileSummary
import io.github.theprismsystem.romnibus.core.library.LibraryFile
import io.github.theprismsystem.romnibus.core.library.LibraryPools
import io.github.theprismsystem.romnibus.core.library.LibraryStore
import io.github.theprismsystem.romnibus.core.names.defaultLanguages
import io.github.theprismsystem.romnibus.core.names.parseName
import io.github.theprismsystem.romnibus.core.platform.Platforms

/** A platform tab: [files] counts every file of the pool's folders, tracks too, and [games] the distinct games. */
data class PlatformTab(
    val pool: String,
    val label: String,
    val line: Line,
    val games: Int,
    val files: Int,
)

/** Where the library view reads its tabs and rows. */
interface RowSource {
    fun platforms(): List<PlatformTab>

    fun rows(pool: String): List<LibraryRow>

    fun tracks(sheetId: Long): List<LibraryFile>
}

/** The library's rows, a pool at a time. */
class LibraryRows(
    private val library: LibraryStore,
) : RowSource {
    /** The populated pools by line, then by their place in the line. */
    override fun platforms(): List<PlatformTab> =
        library.reads
            .summaries()
            .groupBy { LibraryPools.poolOf(it.platform) }
            .mapNotNull { (pool, files) -> tab(pool, files) }
            .sortedWith(compareBy<PlatformTab> { it.line }.thenBy { PlatformLines.order(it.pool) }.thenBy { it.pool })

    override fun rows(pool: String): List<LibraryRow> {
        val platforms = membersOf(pool)
        val files = library.reads.inPlatforms(platforms)
        val identities = library.reads.identitiesIn(platforms)
        val trackSizes =
            files
                .filter { it.kind == FileKind.TRACK }
                .groupBy { it.discId }
                .mapValues { (_, tracks) -> tracks.sumOf { it.size } }
        return files.filter { it.kind != FileKind.TRACK }.map { row(it, identities[it.id], trackSizes[it.id] ?: 0) }
    }

    override fun tracks(sheetId: Long): List<LibraryFile> = library.reads.tracksOf(sheetId)

    private fun row(
        file: LibraryFile,
        identity: Identity?,
        trackSize: Long,
    ): LibraryRow {
        val title = identity?.arcade?.description ?: identity?.datGame ?: file.relPath.substringAfterLast('/')
        val name = parseName(title)
        return LibraryRow(
            fileId = file.id,
            rootId = file.rootId,
            folder = file.folder,
            relPath = file.relPath,
            kind = file.kind,
            container = file.container,
            hashes = file.hashed().mainEntry,
            title = title,
            matched = identity?.kind in MATCHED,
            regions = name.regions.map { it.label },
            languages = name.languages.ifEmpty { defaultLanguages(name.regions) },
            size = file.size + trackSize,
            remark = Remark.of(file.error, identity),
            identity = identity,
        )
    }

    /**
     * The tab for [pool], labelled after its folder with the most rows (the one named like the pool on a tie), or null
     * when it has only tracks.
     */
    private fun tab(
        pool: String,
        files: List<FileSummary>,
    ): PlatformTab? {
        val rows = files.filter { it.kind != FileKind.TRACK }
        val home =
            rows
                .groupingBy { it.platform }
                .eachCount()
                .entries
                .sortedWith(
                    compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key == pool },
                ).firstOrNull() ?: return null
        val (matched, unmatched) = rows.partition { it.match in MATCHED }
        val games = matched.map { it.datGame ?: it.relPath }.toSet().size + unmatched.size
        return PlatformTab(pool, PlatformLines.label(home.key), PlatformLines.lineOf(pool), games, files.size)
    }

    private fun membersOf(pool: String): List<String> =
        (
            Platforms.all.values
                .filter { (it.pool ?: it.folder) == pool }
                .map { it.folder } + pool
        ).distinct()

    private companion object {
        val MATCHED = setOf(MatchKind.HASH, MatchKind.ARCADE, MatchKind.NAME)
    }
}
