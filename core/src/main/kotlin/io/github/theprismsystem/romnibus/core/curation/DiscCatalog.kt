package io.github.theprismsystem.romnibus.core.curation

import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.names.normalizeTitle
import io.github.theprismsystem.romnibus.core.names.parseName
import io.github.theprismsystem.romnibus.core.names.withoutPartTags
import io.github.theprismsystem.romnibus.core.platform.PlatformMap

/** Which discs a release has, so a set missing one can be told from a complete one. */
fun interface DiscCatalog {
    /** The disc numbers of the release named [setName] on [platform], or null when the catalog doesn't know it. */
    fun discs(
        platform: PlatformMap,
        setName: String,
    ): Set<Int>?
}

/** A disc catalog read from the platform's own DATs, which name each disc of a release. */
class DatDiscCatalog(
    private val dats: DatStore,
) : DiscCatalog {
    override fun discs(
        platform: PlatformMap,
        setName: String,
    ): Set<Int>? {
        val titleKey = normalizeTitle(parseName(setName).title)
        return (listOfNotNull(platform.dat) + platform.datAliases)
            .flatMap { dats.gamesByTitle(it, titleKey) }
            .filter { withoutPartTags(it).equals(setName, ignoreCase = true) }
            .mapNotNull { parseName(it).disc }
            .toSet()
            .ifEmpty { null }
    }
}
