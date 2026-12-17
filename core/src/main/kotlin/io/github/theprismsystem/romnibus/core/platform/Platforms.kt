package io.github.theprismsystem.romnibus.core.platform

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private class PlatformFile(
    @SerialName("_sources") val sources: Map<String, String>,
    val platforms: List<PlatformMap>,
)

/** The bundled platform map, `platforms.json`, by folder. */
object Platforms {
    val all: Map<String, PlatformMap> by lazy {
        val text =
            checkNotNull(Platforms::class.java.getResourceAsStream("/platforms.json")) { "platforms.json is missing" }
        parsePlatforms(text.use { it.readBytes().decodeToString() })
    }

    /**
     * The platform a library folder holds: the one whose ES-DE folder is [name], ignoring case, else the first in file
     * order whose RomM slug is [name]. Several ES-DE folders can share a slug (pcenginecd and tg-cd are both
     * turbografx-cd), and the first is the long-standing one.
     */
    fun forFolder(name: String): PlatformMap? =
        all.values.firstOrNull { it.folder.equals(name, ignoreCase = true) }
            ?: all.values.firstOrNull { it.romm.equals(name, ignoreCase = true) }

    /**
     * [datName] and every other name the platforms that own it give their DAT: libretro's and the official one. A
     * DAT under any of them serves the same platforms.
     */
    fun datNames(datName: String): Set<String> =
        all.values
            .filter { it.ownsDat(datName) }
            .flatMap { listOfNotNull(it.dat) + it.datAliases }
            .toSet() + datName

    /** The folder a DAT's files belong in: the pool's home among the platforms using it, else the first by name. */
    fun forDat(datName: String): String? {
        val users = all.values.filter { it.ownsDat(datName) }
        return (users.firstOrNull { it.pool == it.folder } ?: users.minByOrNull { it.folder })?.folder
    }
}

/** Reads a platform map. Unknown fields fail, so a typo can't silently drop a value. */
internal fun parsePlatforms(json: String): Map<String, PlatformMap> {
    val platforms = Json.decodeFromString<PlatformFile>(json).platforms
    val folders = platforms.map { it.folder }
    require(folders.toSet().size == folders.size) {
        "Folders appear twice: ${folders.groupBy { it }.filterValues { it.size > 1 }.keys}"
    }
    return platforms.associateBy { it.folder }
}
