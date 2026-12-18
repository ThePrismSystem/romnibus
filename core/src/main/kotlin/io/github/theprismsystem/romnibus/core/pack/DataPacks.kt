package io.github.theprismsystem.romnibus.core.pack

import io.github.theprismsystem.romnibus.core.curation.CurationFileInfo
import io.github.theprismsystem.romnibus.core.dat.DatInfo
import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.platform.PlatformMap
import io.github.theprismsystem.romnibus.core.platform.Platforms
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object DataPacks {
    /** The newest manifest format this version reads. */
    const val FORMAT = 1

    const val DAT = "dat"

    /** A Retool clone list, named by the platform map's `retool` name. Apps before Retool data read only [DAT]. */
    const val CLONE_LIST = "clone_list"

    /** Retool's language metadata for a platform, named by its `retool` name. */
    const val RETOOL_METADATA = "retool_metadata"

    /** Retool's `internal-config.json`, with the edition tables, named `internal-config`. */
    const val RETOOL_CONFIG = "retool_config"

    /** The license of a source whose terms ask for it to travel with the data, named after the source. */
    const val LICENSE = "license"

    // A newer pack may add fields; only a new format may change or remove them.
    private val json = Json { ignoreUnknownKeys = true }
    private val pretty = Json { prettyPrint = true }

    /**
     * Reads a manifest. A format past [FORMAT] throws [UnsupportedPackFormatException], before the rest is read, since
     * a newer format may lay it out differently. Anything malformed throws [DataPackException].
     */
    fun parse(text: String): DataPackManifest {
        val format =
            readable {
                json
                    .parseToJsonElement(text)
                    .jsonObject["format"]
                    ?.jsonPrimitive
                    ?.int
            }
        if (format != null && format > FORMAT) throw UnsupportedPackFormatException(format)
        return readable { json.decodeFromString(DataPackManifest.serializer(), text) }
    }

    // SerializationException and NumberFormatException are both IllegalArgumentExceptions.
    private fun <T> readable(read: () -> T): T =
        try {
            read()
        } catch (e: IllegalArgumentException) {
            throw DataPackException("The data pack's manifest can't be read", e)
        }

    fun encode(manifest: DataPackManifest): String = pretty.encodeToString(DataPackManifest.serializer(), manifest)

    /**
     * The files in [manifest] that the library's [folders] (ES-DE folder names) want and don't have yet, in manifest
     * order: their DATs, the clone lists and metadata named by their `retool` names, and Retool's config and license
     * always. A file is left out when the same bytes are installed, and a DAT also when the user imported one under its
     * name or another name of a platform that owns it, so an official DAT stays the only one for its platform.
     */
    fun pending(
        manifest: DataPackManifest,
        installed: List<DatInfo>,
        curation: List<CurationFileInfo>,
        folders: Collection<String>,
    ): List<PackFile> {
        val platforms = folders.mapNotNull { Platforms.all[it] }
        val active = installed.associateBy { it.name }
        val have = curation.associate { (it.kind to it.name) to it.sha256 }
        return manifest.files.filter { file ->
            val wanted = file.kind == RETOOL_CONFIG || file.kind == LICENSE || platforms.any { it.wants(file) }
            wanted &&
                if (file.kind == DAT) {
                    active[file.name]?.sha256 != file.contentSha256 &&
                        Platforms.datNames(file.name).none { active[it]?.source == DatSource.IMPORTED }
                } else {
                    have[file.kind to file.name] != file.contentSha256
                }
        }
    }

    /**
     * What [release], the newest pack or null when none is published, has for the library's [folders], named as
     * ES-DE or RomM names them. A folder no platform has is left out. A new license alone isn't an update: it comes
     * with the next one.
     */
    fun check(
        release: PackRelease?,
        installed: List<DatInfo>,
        curation: List<CurationFileInfo>,
        folders: Collection<String>,
    ): PackCheck {
        if (release == null) return PackCheck.UpToDate
        val platforms = folders.mapNotNull { Platforms.forFolder(it) }.distinct()
        val files = pending(release.manifest, installed, curation, platforms.map { it.folder })
        val names = files.flatMap { file -> platforms.filter { it.wants(file) }.map { it.name } }.distinct()
        return if (files.all { it.kind == LICENSE }) {
            PackCheck.UpToDate
        } else {
            PackCheck.Available(release, files, names, files.any { it.kind == RETOOL_CONFIG })
        }
    }

    private fun PlatformMap.wants(file: PackFile) =
        when (file.kind) {
            DAT -> ownsDat(file.name) || arcadeDats.any { it.datName == file.name }
            CLONE_LIST, RETOOL_METADATA -> retool == file.name
            else -> false
        }
}
