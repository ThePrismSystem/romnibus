package io.github.theprismsystem.romnibus.tools

import io.github.theprismsystem.romnibus.core.dat.DatGame
import io.github.theprismsystem.romnibus.core.dat.DatHeader
import io.github.theprismsystem.romnibus.core.dat.DatParser
import io.github.theprismsystem.romnibus.core.dat.DatSink
import io.github.theprismsystem.romnibus.core.pack.DataPackManifest
import io.github.theprismsystem.romnibus.core.pack.DataPacks
import io.github.theprismsystem.romnibus.core.pack.PackFile
import io.github.theprismsystem.romnibus.core.pack.PackSource
import io.github.theprismsystem.romnibus.core.platform.ArcadeDatId
import io.github.theprismsystem.romnibus.core.platform.PlatformKind
import io.github.theprismsystem.romnibus.core.platform.Platforms
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.security.DigestInputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import kotlin.io.path.exists
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name

data class BuildReport(
    val manifest: DataPackManifest,
    /** DAT names the platform map or the arcade table wants that the checkout didn't have, sorted. */
    val missing: List<String>,
)

private const val SOURCE = "libretro-database"
private const val NO_INTRO = "metadat/no-intro"
private const val REDUMP = "metadat/redump"
private const val XZ_PRESET = 6

/**
 * Arcade DATs come from fixed paths. libretro's `MAME.dat` and `FBNeo - Arcade Games.dat` list whole zips, so they
 * can't match the ROMs inside a set; these list every ROM.
 */
private val ARCADE_SOURCES =
    mapOf(
        ArcadeDatId.FBNEO_ARCADE to "metadat/fbneo-split/FinalBurn Neo (ClrMame Pro XML, Arcade only).dat",
        ArcadeDatId.MAME_2003_PLUS to "metadat/mame/MAME 2003-Plus XML.xml",
        ArcadeDatId.MAME_2010 to "metadat/mame/MAME 2010 XML.xml",
        ArcadeDatId.MAME_2016 to "metadat/mame/MAME 2016 XML (Arcade Only).xml",
    )

/** Builds a data pack in [out] from a libretro-database checkout at [libretro]: an xz asset per DAT and a manifest. */
class DataPackBuilder(
    private val libretro: Path,
    private val out: Path,
) {
    private class Found(
        val path: String,
        val name: String,
        val version: String?,
        val games: Long,
    )

    fun build(
        commit: String,
        version: String,
    ): BuildReport {
        Files.createDirectories(out)
        val wanted =
            Platforms.all.values
                .mapNotNull { it.dat }
                .toSet()
        val dats =
            (scan(NO_INTRO) + scan(REDUMP)).filter { it.name in wanted }.groupBy { it.name }.map { (name, found) ->
                choose(name, found)
            }
        val arcade =
            ARCADE_SOURCES.mapNotNull { (id, path) ->
                libretro.resolve(path).takeIf { it.isRegularFile() }?.let { read(path, id.datName) }
            }
        val files = (dats + arcade).map(::pack).sortedBy { it.asset }
        val manifest =
            DataPackManifest(
                format = DataPacks.FORMAT,
                version = version,
                sources =
                    listOf(
                        PackSource(SOURCE, "https://github.com/libretro/libretro-database", commit, "CC-BY-SA-4.0"),
                    ),
                files = files,
            )
        Files.writeString(out.resolve("manifest.json"), DataPacks.encode(manifest) + "\n")
        val found = files.map { it.name }.toSet()
        val missing = (wanted + ARCADE_SOURCES.keys.map { it.datName }).filterNot { it in found }.sorted()
        return BuildReport(manifest, missing)
    }

    private fun scan(folder: String): List<Found> {
        val dir = libretro.resolve(folder)
        if (!dir.exists()) return emptyList()
        return dir.listDirectoryEntries("*.dat").sortedBy { it.name }.map { read("$folder/${it.name}", null) }
    }

    /** A name in both folders is a disc platform's in Redump and a cartridge platform's in No-Intro. */
    private fun choose(
        name: String,
        found: List<Found>,
    ): Found {
        if (found.size == 1) return found.single()
        val disc = Platforms.all.values.any { it.ownsDat(name) && it.kind == PlatformKind.DISC }
        val folder = if (disc) REDUMP else NO_INTRO
        return checkNotNull(found.singleOrNull { it.path.startsWith("$folder/") }) {
            "More than one DAT is named $name: ${found.joinToString { it.path }}"
        }
    }

    /** Parses the whole DAT, so one that doesn't parse fails the build instead of the app. */
    private fun read(
        path: String,
        nameOverride: String?,
    ): Found {
        val counter = Counter()
        try {
            Files.newInputStream(libretro.resolve(path)).buffered().use { DatParser.parse(it, counter) }
        } catch (e: IOException) {
            throw IllegalStateException("$path can't be read: ${e.message}", e)
        }
        val header = checkNotNull(counter.header) { "$path has no header" }
        return Found(path, nameOverride ?: header.name, header.version, counter.games)
    }

    private fun pack(found: Found): PackFile {
        val asset =
            found.name
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "-")
                .trim('-') + ".dat.xz"
        val content = MessageDigest.getInstance("SHA-256")
        val packed = MessageDigest.getInstance("SHA-256")
        Files.newInputStream(libretro.resolve(found.path)).use { input ->
            DigestOutputStream(Files.newOutputStream(out.resolve(asset)), packed).use { file ->
                XZOutputStream(file, LZMA2Options(XZ_PRESET)).use { xz -> DigestInputStream(input, content).copyTo(xz) }
            }
        }
        return PackFile(
            kind = DataPacks.DAT,
            asset = asset,
            name = found.name,
            version = found.version,
            source = SOURCE,
            path = found.path,
            size = Files.size(out.resolve(asset)),
            sha256 = hex(packed.digest()),
            contentSha256 = hex(content.digest()),
            games = found.games,
        )
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    private class Counter : DatSink {
        var header: DatHeader? = null
        var games = 0L

        override fun header(header: DatHeader) {
            this.header = header
        }

        override fun game(game: DatGame) {
            games++
        }
    }
}
