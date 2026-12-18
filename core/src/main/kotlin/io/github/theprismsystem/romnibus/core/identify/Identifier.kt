package io.github.theprismsystem.romnibus.core.identify

import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.dat.RomHit
import io.github.theprismsystem.romnibus.core.dat.RomQuery
import io.github.theprismsystem.romnibus.core.hash.AltKind
import io.github.theprismsystem.romnibus.core.hash.Container
import io.github.theprismsystem.romnibus.core.hash.EntryHash
import io.github.theprismsystem.romnibus.core.hash.HashedFile
import io.github.theprismsystem.romnibus.core.names.normalizeTitle
import io.github.theprismsystem.romnibus.core.names.parseName
import io.github.theprismsystem.romnibus.core.platform.PlatformKind
import io.github.theprismsystem.romnibus.core.platform.PlatformMap
import io.github.theprismsystem.romnibus.core.platform.Platforms

/** Identifies hashed files against the DATs in [dats], by hash first and then by name, and flags misfiled ones. */
class Identifier(
    private val dats: DatStore,
) {
    /**
     * On an arcade platform, [arcade] matches the file's entries against the folder's arcade DAT first. A set it finds
     * is the identity: a hash hit on one ROM, and any misfile that hit would raise, says less than the whole set.
     */
    fun identify(
        file: HashedFile,
        platform: PlatformMap,
        arcade: ArcadeMatcher? = null,
    ): Identity {
        val set =
            arcade
                // A CHD beside an arcade set is a disk image with no CRC32 to match the set's ROMs by.
                ?.takeIf { platform.kind == PlatformKind.ARCADE && file.container != Container.CHD }
                ?.match(file.entries, file.name.substringBeforeLast('.'))
        return when {
            platform.kind == PlatformKind.SWITCH -> Identity(MatchKind.UNHASHED)
            set != null -> Identity(MatchKind.ARCADE, datGame = set.set, arcade = set)
            else -> byHash(file, platform)
        }
    }

    /** A hash hit, else for non-arcade platforms a name match, with any misfile. */
    private fun byHash(
        file: HashedFile,
        platform: PlatformMap,
    ): Identity {
        val main = file.mainEntry
        val hit = main?.let { hashHit(it, platform) }
        val identity =
            when {
                hit != null ->
                    Identity(
                        kind = MatchKind.HASH,
                        datGame = hit.rom.gameName,
                        datRom = hit.rom.romName,
                        // A CHD hit matches the image it was made from, never the CHD's own bytes.
                        exactContent = hit.altKind == null && file.container != Container.CHD,
                        altKind = hit.altKind,
                    )
                platform.kind == PlatformKind.ARCADE -> Identity()
                else -> byName(file, main, platform)
            }
        return identity.copy(misfile = detectMisfile(file, platform, hit != null, hit?.foreignFolder))
    }

    /** A ROM hit; [altKind] is set when it came through the alternate hashes. */
    private class Hit(
        val rom: RomHit,
        val altKind: AltKind?,
        val foreignFolder: String?,
    )

    /**
     * The file's own hashes are looked up, then its alternate ones. A hit in the platform's own DAT wins; otherwise the
     * first hit in a DAT whose folder is outside the platform's pool. DATs that map to no folder are skipped.
     */
    private fun hashHit(
        entry: EntryHash,
        platform: PlatformMap,
    ): Hit? {
        val alt = entry.alt
        val hits =
            dats.findRoms(RomQuery(entry.sha1, entry.md5, entry.crc32, entry.size)).map { it to null } +
                alt
                    ?.let { a ->
                        dats.findRoms(RomQuery(a.hashes.sha1, a.hashes.md5, a.hashes.crc32, a.size)).map {
                            it to
                                a.kind
                        }
                    }.orEmpty()
        hits.firstOrNull { platform.ownsDat(it.first.datName) }?.let { (rom, altKind) ->
            return Hit(rom, altKind, null)
        }
        return hits.firstNotNullOfOrNull { (rom, altKind) ->
            foreignFolder(rom.datName, platform)?.let { Hit(rom, altKind, it) }
        }
    }

    private fun stem(name: String) = name.substringAfterLast('/').substringBeforeLast('.')

    private fun foreignFolder(
        datName: String,
        platform: PlatformMap,
    ): String? = Platforms.forDat(datName)?.takeUnless { platform.samePool(Platforms.all.getValue(it)) }

    /**
     * The file's name, then for an archive its main entry's name, looked up in the platform's DAT: first as a whole
     * game name, which keeps the region and disc, then by title.
     */
    private fun byName(
        file: HashedFile,
        main: EntryHash?,
        platform: PlatformMap,
    ): Identity {
        val inner = main?.name.takeIf { file.container != Container.RAW }
        val names = listOfNotNull(file.name, inner)
        val owned = listOfNotNull(platform.dat) + platform.datAliases
        val game =
            owned.firstNotNullOfOrNull { dat -> names.firstNotNullOfOrNull { dats.gameByName(dat, stem(it))?.name } }
                ?: owned.firstNotNullOfOrNull { dat ->
                    names.firstNotNullOfOrNull {
                        dats
                            .gamesByTitle(
                                dat,
                                normalizeTitle(parseName(it).title),
                            ).firstOrNull()
                    }
                }
        return when {
            game != null -> Identity(MatchKind.NAME, game)
            file.entries.isEmpty() && file.error == null -> Identity(MatchKind.UNHASHED)
            else -> Identity()
        }
    }
}
