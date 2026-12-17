package io.github.theprismsystem.romnibus.core.identify

import io.github.theprismsystem.romnibus.core.dat.DatGameRow
import io.github.theprismsystem.romnibus.core.dat.DatRom
import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.hash.EntryHash
import io.github.theprismsystem.romnibus.core.hash.HashedFile
import io.github.theprismsystem.romnibus.core.platform.ArcadeDatId
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
sealed interface SetStatus {
    @Serializable
    @SerialName("complete")
    data object Complete : SetStatus

    /** A split clone: its own ROMs are all there, and it runs once the parent's set is beside it. */
    @Serializable
    @SerialName("split_needs_parent")
    data object SplitNeedsParent : SetStatus

    @Serializable
    @SerialName("incomplete")
    data class Incomplete(
        val missing: Int,
    ) : SetStatus

    /** Matched by name only, with no hashes to check. */
    @Serializable
    @SerialName("unknown")
    data object Unknown : SetStatus
}

/** The arcade set a zip holds, and whether it's [misnamed] (its file name isn't the set name). */
@Serializable
data class ArcadeMatch(
    val set: String,
    val parent: String?,
    val romof: String?,
    val isBios: Boolean,
    val description: String,
    val year: String?,
    val manufacturer: String?,
    val status: SetStatus,
    val misnamed: Boolean,
)

private data class RomKey(
    val crc32: String,
    val size: Long,
)

private fun keys(roms: List<DatRom>): Set<RomKey> =
    roms
        .mapNotNull { rom ->
            rom.crc32?.let {
                RomKey(it, rom.size)
            }
        }.toSet()

private class Coverage {
    var ownTotal = 0
    var ownMatched = 0
    var parentTotal = 0
    var parentMatched = 0
    var biosMatched = 0

    /** Every ROM of the set the zip holds, BIOS ROMs included, though those don't count toward its status. */
    val present get() = ownMatched + parentMatched + biosMatched

    fun status(): SetStatus =
        when {
            ownMatched < ownTotal -> SetStatus.Incomplete(ownTotal - ownMatched)
            parentMatched < parentTotal -> SetStatus.SplitNeedsParent
            else -> SetStatus.Complete
        }
}

/** Matches zips against the arcade DAT [datName] by the CRC32 and size of the ROMs inside. */
class ArcadeMatcher(
    private val dats: DatStore,
    val datName: String,
) {
    /**
     * The best set for the entries: one named like [fileStem] with none of its own ROMs missing, then the one with the
     * most of its ROMs present (BIOS and parent ROMs too, so a non-merged zip isn't taken for its BIOS), then fewest of
     * its own missing, then named like [fileStem], then a parent over a clone, then the first in DAT order. A set
     * qualifies only with at least one of its own ROMs present. With none, the set named [fileStem], if any.
     */
    fun match(
        entries: List<EntryHash>,
        fileStem: String,
    ): ArcadeMatch? {
        val zip = entries.mapNotNull { entry -> entry.crc32?.let { RomKey(it, entry.size) } }.toSet()
        val best =
            zip
                .flatMap { dats.gamesWithRom(datName, it.crc32, it.size) }
                .distinct()
                .sorted()
                .map { dats.game(it).let { game -> game to coverage(game, zip) } }
                .filter { (_, coverage) -> coverage.ownMatched > 0 }
                .maxWithOrNull(
                    compareBy<Pair<DatGameRow, Coverage>>(
                        { (game, c) -> game.name.equals(fileStem, ignoreCase = true) && c.ownMatched == c.ownTotal },
                        { (_, c) -> c.present },
                        { (_, c) -> -(c.ownTotal - c.ownMatched) },
                        { (game, _) -> game.name.equals(fileStem, ignoreCase = true) },
                        { (game, _) -> game.cloneof == null },
                    ),
                )
        if (best != null) return toMatch(best.first, fileStem, best.second.status())
        return dats.gameByName(datName, fileStem)?.let { game ->
            toMatch(game, fileStem, if (entries.isEmpty()) SetStatus.Unknown else coverage(game, zip).status())
        }
    }

    /** The sets [set] needs beside it: its parent and BIOS, and theirs, nearest first. */
    fun dependencies(set: String): List<String> {
        val out = mutableListOf<String>()
        val seen = mutableSetOf(set.lowercase())
        val pending = ArrayDeque(listOf(set))
        while (pending.isNotEmpty()) {
            val game = dats.gameByName(datName, pending.removeLast()) ?: continue
            for (next in listOfNotNull(game.romof, game.cloneof)) {
                if (seen.add(next.lowercase())) {
                    out += next
                    pending += next
                }
            }
        }
        return out
    }

    fun isBios(set: String): Boolean = dats.gameByName(datName, set)?.isBios == true

    /**
     * Counts [game]'s ROMs present in [zip]. BIOS ROMs don't count. For a clone, ROMs it shares with its parent count
     * apart, so a split clone without them still has all its own.
     */
    private fun coverage(
        game: DatGameRow,
        zip: Set<RomKey>,
    ): Coverage {
        val bios =
            dependencies(game.name)
                .mapNotNull { dats.gameByName(datName, it) }
                .filter { it.isBios }
                .flatMap { keys(dats.roms(it.id)) }
                .toSet()
        val parent =
            game.cloneof
                ?.let { dats.gameByName(datName, it) }
                ?.let { keys(dats.roms(it.id)) }
                .orEmpty()
        val coverage = Coverage()
        for (rom in dats.roms(game.id)) {
            val key = rom.crc32?.let { RomKey(it, rom.size) } ?: continue
            val present = if (key in zip) 1 else 0
            if (key in bios) {
                coverage.biosMatched += present
            } else if (game.cloneof != null && (key in parent || rom.merge != null)) {
                coverage.parentTotal++
                coverage.parentMatched += present
            } else if (rom.merge == null) {
                coverage.ownTotal++
                coverage.ownMatched += present
            }
        }
        return coverage
    }

    private fun toMatch(
        game: DatGameRow,
        fileStem: String,
        status: SetStatus,
    ) = ArcadeMatch(
        set = game.name,
        parent = game.cloneof,
        romof = game.romof,
        isBios = game.isBios,
        description = game.description ?: game.name,
        year = game.year,
        manufacturer = game.manufacturer,
        status = status,
        misnamed = !game.name.equals(fileStem, ignoreCase = true),
    )
}

/**
 * The arcade DAT that runs the most of a folder's zips (sets that are complete or need only their parent). Ties go to
 * the earlier candidate, so list the folder's default DAT first.
 */
fun chooseArcadeDat(
    files: List<HashedFile>,
    candidates: List<Pair<ArcadeDatId, ArcadeMatcher>>,
): ArcadeDatId? {
    fun runnable(matcher: ArcadeMatcher) =
        files.count { file ->
            val status = matcher.match(file.entries, file.name.substringBeforeLast('.'))?.status
            status == SetStatus.Complete || status == SetStatus.SplitNeedsParent
        }
    // Counted once per DAT: matching a whole folder is the expensive part.
    return candidates
        .mapIndexed { index, (id, matcher) -> Triple(id, runnable(matcher), index) }
        .maxWithOrNull(compareBy({ it.second }, { -it.third }))
        ?.first
}
