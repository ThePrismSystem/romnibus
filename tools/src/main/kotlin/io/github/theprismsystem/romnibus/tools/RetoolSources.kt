package io.github.theprismsystem.romnibus.tools

import io.github.theprismsystem.romnibus.core.curation.retool.CloneList
import io.github.theprismsystem.romnibus.core.curation.retool.EditionRules
import io.github.theprismsystem.romnibus.core.curation.retool.RetoolFormatException
import io.github.theprismsystem.romnibus.core.curation.retool.RetoolMetadata
import io.github.theprismsystem.romnibus.core.pack.DataPacks
import io.github.theprismsystem.romnibus.core.platform.PlatformKind
import io.github.theprismsystem.romnibus.core.platform.Platforms
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.isRegularFile

/** A file to pack: where it is, what kind of pack file it becomes, and what the manifest says about it. */
internal class PackInput(
    val root: Path,
    val path: String,
    val kind: String,
    val name: String,
    val version: String?,
    val games: Long,
)

internal class RetoolFiles(
    val inputs: List<PackInput>,
    /** Platforms with neither a clone list nor metadata, and the config or license when absent, as "Retool <what>". */
    val missing: List<String>,
)

/**
 * Finds the files a pack takes from a retool-clonelists-metadata checkout at [retool]: a clone list and metadata file
 * for each platform-map `retool` name, the config and the license. Each is parsed first, so one that doesn't read fails
 * the build instead of the app.
 */
internal class RetoolSources(
    private val retool: Path,
) {
    fun find(): RetoolFiles {
        val names =
            Platforms.all.values
                .mapNotNull { it.retool }
                .toSortedSet()
        val missing = mutableListOf<String>()
        val inputs = mutableListOf<PackInput>()
        for (name in names) {
            val lists = listOfNotNull(file("clonelists", name), file("metadata", name))
            if (lists.isEmpty()) missing += "Retool $name"
            inputs +=
                lists.map { (folder, path) -> read(path, if (folder == "clonelists") Kind.CLONE else Kind.META, name) }
        }
        inputs += single(CONFIG_PATH, "config", missing) { read(it, Kind.CONFIG, CONFIG_NAME) }
        inputs +=
            single(LICENSE_PATH, "license", missing) { PackInput(retool, it, DataPacks.LICENSE, LICENSE_NAME, null, 0) }
        return RetoolFiles(inputs, missing)
    }

    /** The folder's file for [name]: the one suffix present, else Redump for a disc platform and No-Intro otherwise. */
    private fun file(
        folder: String,
        name: String,
    ): Pair<String, String>? {
        val present = SUFFIXES.map { "$folder/$name ($it).json" }.filter { retool.resolve(it).isRegularFile() }
        if (present.size < 2) return present.singleOrNull()?.let { folder to it }
        val disc = Platforms.all.values.any { it.retool == name && it.kind == PlatformKind.DISC }
        return folder to present.single { it.endsWith(if (disc) "(Redump).json" else "(No-Intro).json") }
    }

    private fun single(
        path: String,
        what: String,
        missing: MutableList<String>,
        input: (String) -> PackInput,
    ): List<PackInput> {
        if (retool.resolve(path).isRegularFile()) return listOf(input(path))
        missing += "Retool $what"
        return emptyList()
    }

    private fun read(
        path: String,
        kind: Kind,
        name: String,
    ): PackInput {
        val text = Files.readString(retool.resolve(path))
        val games =
            try {
                when (kind) {
                    Kind.CLONE -> CloneList.parse(text).variants.toLong()
                    Kind.META -> RetoolMetadata.parse(text).entries.toLong()
                    Kind.CONFIG -> {
                        EditionRules.parse(text)
                        0L
                    }
                }
            } catch (e: RetoolFormatException) {
                throw IllegalStateException("$path can't be read: ${e.message}", e)
            }
        return PackInput(retool, path, kind.packKind, name, null, games)
    }

    private enum class Kind(
        val packKind: String,
    ) {
        CLONE(DataPacks.CLONE_LIST),
        META(DataPacks.RETOOL_METADATA),
        CONFIG(DataPacks.RETOOL_CONFIG),
    }

    private companion object {
        val SUFFIXES = listOf("No-Intro", "Redump")
        const val CONFIG_PATH = "config/internal-config.json"
        const val CONFIG_NAME = "internal-config"
        const val LICENSE_PATH = "LICENSE"
        const val LICENSE_NAME = "retool-clonelists-metadata"
    }
}
