package io.github.theprismsystem.romnibus.core.library

import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.disc.DiscIdentifier
import io.github.theprismsystem.romnibus.core.identify.ArcadeMatcher
import io.github.theprismsystem.romnibus.core.identify.Identifier
import io.github.theprismsystem.romnibus.core.identify.Identity
import io.github.theprismsystem.romnibus.core.identify.MatchKind
import io.github.theprismsystem.romnibus.core.identify.Misfile
import io.github.theprismsystem.romnibus.core.identify.MisfileReason
import io.github.theprismsystem.romnibus.core.identify.arcadeOverlaps
import io.github.theprismsystem.romnibus.core.identify.crossFolderGbDuplicates
import io.github.theprismsystem.romnibus.core.platform.PlatformKind
import io.github.theprismsystem.romnibus.core.platform.PlatformMap
import io.github.theprismsystem.romnibus.core.platform.Platforms

/**
 * Identifies every file in the library from its stored hashes against the DATs in use, so a new DAT re-identifies the
 * library without reading a file. Tracks, playlists and game folders get no identity of their own.
 */
class LibraryIdentifier(
    private val library: LibraryStore,
    private val dats: DatStore,
) {
    private val identifier = Identifier(dats)
    private val discs = DiscIdentifier(dats)

    fun identifyAll() {
        val files = library.files.all()
        val tracks = files.filter { it.kind == FileKind.TRACK }.groupBy { it.discId }
        val matchers = mutableMapOf<String, ArcadeMatcher?>()
        val identities =
            files
                .mapNotNull { file ->
                    val platform = Platforms.all[file.platform] ?: return@mapNotNull null
                    val matcher = matchers.getOrPut(platform.folder) { matcherFor(platform) }
                    identify(file, platform, tracks[file.id].orEmpty(), matcher)?.let { file.id to it }
                }.toMap()
        val crossFolder = crossFolder(files, identities)
        val populated = library.files.populated()
        val roots = files.associate { it.id to it.rootId }
        library.identities.replaceAll(
            identities.mapValues { (id, identity) ->
                identity.copy(
                    misfile = (crossFolder[id] ?: identity.misfile)?.let { home(it, roots.getValue(id), populated) },
                )
            },
        )
    }

    private fun identify(
        file: LibraryFile,
        platform: PlatformMap,
        tracks: List<LibraryFile>,
        matcher: ArcadeMatcher?,
    ): Identity? =
        when (file.kind) {
            FileKind.ROM -> identifier.identify(file.hashed(), platform, matcher)
            FileKind.DISC_SHEET -> disc(file, platform, tracks)
            FileKind.TRACK, FileKind.PLAYLIST, FileKind.GAME_FOLDER -> null
        }

    // The first of the platform's arcade DATs that's installed.
    private fun matcherFor(platform: PlatformMap): ArcadeMatcher? =
        platform.arcadeDats
            .takeIf { platform.kind == PlatformKind.ARCADE }
            ?.firstOrNull { dats.active(it.datName) != null }
            ?.let { ArcadeMatcher(dats, it.datName) }

    /** A sheet's tracks, by path, against the platform's DAT in use; with no hash match, the sheet's name. */
    private fun disc(
        sheet: LibraryFile,
        platform: PlatformMap,
        tracks: List<LibraryFile>,
    ): Identity {
        val datName = (listOfNotNull(platform.dat) + platform.datAliases).firstOrNull { dats.active(it) != null }
        val entries = tracks.sortedBy { it.relPath }.mapNotNull { it.hashed().mainEntry }
        val match = datName?.let { discs.identify(entries, it) }
        return match?.let { Identity(MatchKind.HASH, datGame = it.game, disc = it) }
            ?: identifier.identify(sheet.hashed().copy(entries = emptyList()), platform)
    }

    /**
     * Misfiles only the whole library shows: dual-mode GB carts also in a GBC folder, and arcade sets in two folders.
     */
    private fun crossFolder(
        files: List<LibraryFile>,
        identities: Map<Long, Identity>,
    ): Map<Long, Misfile> {
        fun identified(platform: String) =
            files.filter { it.platform == platform && it.id in identities }.map {
                Triple(it.id, it.hashed(), identities.getValue(it.id))
            }
        val gb = crossFolderGbDuplicates(identified(GB), identified(GBC))
        // An overlap is between folders under one root; the same folder name under two roots is one place to the user.
        val arcade =
            files
                .mapNotNull { file -> identities[file.id]?.arcade?.let { Triple(file, file.folder, it.set) } }
                .groupBy { (file, _, _) -> file.rootId }
                .flatMap { (_, sets) -> arcadeOverlaps(sets.groupBy({ it.second }, { it.first.id to it.third })) }
        return (gb + arcade).toMap()
    }

    // An arcade overlap already names a folder the user has; other targets are ES-DE names.
    private fun home(
        misfile: Misfile,
        rootId: Long,
        populated: List<PopulatedFolder>,
    ) = if (misfile.reason == MisfileReason.ARCADE_OVERLAP) {
        misfile
    } else {
        misfile.copy(targetFolder = LibraryPools.home(misfile.targetFolder, rootId, populated))
    }

    private companion object {
        const val GB = "gb"
        const val GBC = "gbc"
    }
}
