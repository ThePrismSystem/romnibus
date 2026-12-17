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
import io.github.theprismsystem.romnibus.core.identify.chooseArcadeDat
import io.github.theprismsystem.romnibus.core.identify.crossFolderGbDuplicates
import io.github.theprismsystem.romnibus.core.platform.PlatformKind
import io.github.theprismsystem.romnibus.core.platform.PlatformMap
import io.github.theprismsystem.romnibus.core.platform.Platforms
import io.github.theprismsystem.romnibus.core.storage.Hashing

/** What the library was identified from: its rows' revision and a digest of the DATs in use. */
data class IdentifyInputs(
    val revision: Long,
    val dats: String,
)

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

    /**
     * Identifies the library again unless its rows and the DATs in use are what they were at [last], and gives what it
     * identified from. [ensureActive] runs between files, so a cancelled step stops early and stores nothing.
     */
    fun update(
        last: IdentifyInputs?,
        ensureActive: () -> Unit = {},
    ): IdentifyInputs {
        val inputs = IdentifyInputs(library.revision(), datsInUse())
        if (inputs != last) identifyAll(ensureActive)
        return inputs
    }

    fun identifyAll(ensureActive: () -> Unit = {}) {
        val files = library.files.all()
        val tracks = files.filter { it.kind == FileKind.TRACK }.groupBy { it.discId }
        val folders = files.groupBy { it.rootId to it.folder }
        val matchers = mutableMapOf<Pair<Long, String>, ArcadeMatcher?>()
        val identities =
            files
                .mapNotNull { file ->
                    ensureActive()
                    val platform = Platforms.all[file.platform] ?: return@mapNotNull null
                    val folder = file.rootId to file.folder
                    val matcher = matchers.getOrPut(folder) { matcherFor(platform, folders.getValue(folder)) }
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

    // Of the platform's arcade DATs that are installed, the one that runs most of the folder's sets. Matching is the
    // slow part, so the sets are counted on a sample spread across the folder.
    private fun matcherFor(
        platform: PlatformMap,
        folder: List<LibraryFile>,
    ): ArcadeMatcher? {
        if (platform.kind != PlatformKind.ARCADE) return null
        val installed =
            platform.arcadeDats
                .filter { dats.active(it.datName) != null }
                .map { it to ArcadeMatcher(dats, it.datName) }
        val roms = folder.filter { it.kind == FileKind.ROM }
        val step = roms.size / ARCADE_SAMPLE + 1
        val chosen = chooseArcadeDat(roms.filterIndexed { i, _ -> i % step == 0 }.map { it.hashed() }, installed)
        return installed.firstOrNull { it.first == chosen }?.second
    }

    private fun datsInUse() =
        Hashing.sha256(
            dats
                .dats()
                .sortedBy { it.name }
                .joinToString("\n") { "${it.name}=${it.sha256}" }
                .byteInputStream(),
        )

    /** A sheet's tracks, by path, against the platform's DAT in use; with no hash match, the sheet's name. */
    private fun disc(
        sheet: LibraryFile,
        platform: PlatformMap,
        tracks: List<LibraryFile>,
    ): Identity {
        val datName = (listOfNotNull(platform.dat) + platform.datAliases).firstOrNull { dats.active(it) != null }
        val entries = tracks.sortedBy { it.relPath }.mapNotNull { it.hashed().mainEntry }
        val match = datName?.let { discs.identify(entries, it) }
        // With its entries emptied the sheet reads as unhashed, but its tracks were hashed and matched nothing.
        return match?.let { Identity(MatchKind.HASH, datGame = it.game, disc = it) }
            ?: identifier
                .identify(sheet.hashed().copy(entries = emptyList()), platform)
                .takeIf { it.kind != MatchKind.UNHASHED }
            ?: Identity()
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
                .mapNotNull { file ->
                    // A BIOS set such as neogeo.zip belongs in every folder whose games need it.
                    identities[file.id]?.arcade?.takeUnless { it.isBios }?.let { Triple(file, file.folder, it.set) }
                }.groupBy { (file, _, _) -> file.rootId }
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
        const val ARCADE_SAMPLE = 200
    }
}
