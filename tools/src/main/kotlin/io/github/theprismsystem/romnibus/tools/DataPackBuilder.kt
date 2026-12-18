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
    /**
     * DAT names the platform map or the arcade table wants that the libretro checkout didn't have, and "Retool" with
     * each platform the Retool checkout had neither file for (or "config" or "license"), sorted.
     */
    val missing: List<String>,
)

private const val SOURCE = "libretro-database"
private const val RETOOL_SOURCE = "retool"
private const val RETOOL_URL = "https://github.com/unexpectedpanda/retool-clonelists-metadata"

/** What each kind's asset name ends in, after the slug of its name. */
private val ASSET_SUFFIXES =
    mapOf(
        DataPacks.DAT to ".dat.xz",
        DataPacks.CLONE_LIST to ".clone-list.json.xz",
        DataPacks.RETOOL_METADATA to ".retool-metadata.json.xz",
        DataPacks.RETOOL_CONFIG to ".retool-config.json.xz",
        DataPacks.LICENSE to ".license.txt.xz",
    )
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

/**
 * Builds a data pack in [out] from a libretro-database checkout at [libretro] and a retool-clonelists-metadata checkout
 * at [retool]: an xz asset per file and a manifest.
 */
class DataPackBuilder(
    private val libretro: Path,
    private val retool: Path,
    private val out: Path,
) {
    fun build(
        commit: String,
        retoolCommit: String,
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
        val retoolFiles = RetoolSources(retool).find()
        val files = (dats + arcade + retoolFiles.inputs).map(::pack).sortedBy { it.asset }
        val manifest =
            DataPackManifest(
                format = DataPacks.FORMAT,
                version = version,
                sources =
                    listOf(
                        PackSource(SOURCE, "https://github.com/libretro/libretro-database", commit, "CC-BY-SA-4.0"),
                        PackSource(RETOOL_SOURCE, RETOOL_URL, retoolCommit, "BSD-3-Clause"),
                    ),
                files = files,
            )
        Files.writeString(out.resolve("manifest.json"), DataPacks.encode(manifest) + "\n")
        val found = files.filter { it.kind == DataPacks.DAT }.map { it.name }.toSet()
        val missingDats = (wanted + ARCADE_SOURCES.keys.map { it.datName }).filterNot { it in found }
        return BuildReport(manifest, (missingDats + retoolFiles.missing).sorted())
    }

    private fun scan(folder: String): List<PackInput> {
        val dir = libretro.resolve(folder)
        if (!dir.exists()) return emptyList()
        return dir.listDirectoryEntries("*.dat").sortedBy { it.name }.map { read("$folder/${it.name}", null) }
    }

    /** A name in both folders is a disc platform's in Redump and a cartridge platform's in No-Intro. */
    private fun choose(
        name: String,
        found: List<PackInput>,
    ): PackInput {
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
    ): PackInput {
        val counter = Counter()
        try {
            Files.newInputStream(libretro.resolve(path)).buffered().use { DatParser.parse(it, counter) }
        } catch (e: IOException) {
            throw IllegalStateException("$path can't be read: ${e.message}", e)
        }
        val header = checkNotNull(counter.header) { "$path has no header" }
        return PackInput(libretro, path, DataPacks.DAT, nameOverride ?: header.name, header.version, counter.games)
    }

    private fun pack(found: PackInput): PackFile {
        val slug =
            found.name
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "-")
                .trim('-')
        val asset = slug + ASSET_SUFFIXES.getValue(found.kind)
        val content = MessageDigest.getInstance("SHA-256")
        val packed = MessageDigest.getInstance("SHA-256")
        Files.newInputStream(found.root.resolve(found.path)).use { input ->
            DigestOutputStream(Files.newOutputStream(out.resolve(asset)), packed).use { file ->
                XZOutputStream(file, LZMA2Options(XZ_PRESET)).use { xz -> DigestInputStream(input, content).copyTo(xz) }
            }
        }
        return PackFile(
            kind = found.kind,
            asset = asset,
            name = found.name,
            version = found.version,
            source = if (found.kind == DataPacks.DAT) SOURCE else RETOOL_SOURCE,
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
