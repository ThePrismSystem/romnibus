package io.github.theprismsystem.romnibus.core.curation

import io.github.theprismsystem.romnibus.core.curation.retool.CloneList
import io.github.theprismsystem.romnibus.core.curation.retool.EditionRules
import io.github.theprismsystem.romnibus.core.curation.retool.RetoolMetadata
import io.github.theprismsystem.romnibus.core.pack.DataPacks
import io.github.theprismsystem.romnibus.core.platform.PlatformMap
import io.github.theprismsystem.romnibus.core.storage.Hashing
import io.github.theprismsystem.romnibus.core.storage.Storage
import java.io.IOException

/**
 * Reads the Retool files data packs installed. Each version of a file is read once and kept by its hash. A file that's
 * missing or doesn't parse reads as none and adds a line to [problems], so a bad file never stops curation.
 */
class CurationData(
    private val storage: Storage,
    private val files: CurationFiles,
) {
    private val lock = Any()
    private val cloneLists = mutableMapOf<String, CloneList?>()
    private val metadata = mutableMapOf<String, RetoolMetadata?>()
    private val editions = mutableMapOf<String, EditionRules?>()
    private val failures = mutableListOf<String>()

    /** One line for each file version that couldn't be read: `<kind> <name> can't be read: <why>`. */
    val problems: List<String>
        get() = synchronized(lock) { failures.toList() }

    fun cloneList(platform: PlatformMap): CloneList? =
        platform.retool?.let { load(cloneLists, DataPacks.CLONE_LIST, it, CloneList::parse) }

    fun metadata(platform: PlatformMap): RetoolMetadata? =
        platform.retool?.let { load(metadata, DataPacks.RETOOL_METADATA, it, RetoolMetadata::parse) }

    /** Retool's edition tables, or [EditionRules.NONE] when none is installed or it can't be read. */
    fun editions(): EditionRules =
        load(editions, DataPacks.RETOOL_CONFIG, CONFIG, EditionRules::parse) ?: EditionRules.NONE

    /**
     * The SHA-256 over the hashes of [platform]'s clone list, its metadata and the config, whichever are installed, so
     * it changes whenever one of them does. With none installed it's the SHA-256 of the empty string.
     */
    fun digest(platform: PlatformMap): String {
        val named =
            listOfNotNull(
                platform.retool?.let { DataPacks.CLONE_LIST to it },
                platform.retool?.let { DataPacks.RETOOL_METADATA to it },
                DataPacks.RETOOL_CONFIG to CONFIG,
            )
        val parts = named.mapNotNull { (kind, name) -> files.find(kind, name)?.let { "$kind ${it.sha256}" } }
        return Hashing.sha256(parts.joinToString("\n").toByteArray().inputStream())
    }

    private fun <T : Any> load(
        cache: MutableMap<String, T?>,
        kind: String,
        name: String,
        parse: (String) -> T,
    ): T? {
        val file = files.find(kind, name) ?: return null
        return synchronized(lock) {
            if (file.sha256 !in cache) {
                cache[file.sha256] =
                    try {
                        parse(storage.openRead(file.ref).use { it.readBytes().decodeToString() })
                    } catch (e: IOException) {
                        failures += "$kind $name can't be read: ${e.message}"
                        null
                    }
            }
            cache[file.sha256]
        }
    }

    private companion object {
        const val CONFIG = "internal-config"
    }
}
