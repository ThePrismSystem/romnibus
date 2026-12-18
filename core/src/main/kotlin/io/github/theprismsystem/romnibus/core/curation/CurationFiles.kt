package io.github.theprismsystem.romnibus.core.curation

import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.storage.Ref
import java.time.Clock

/** A Retool file a data pack installed: its pack kind, its name and the SHA-256 of its content. */
data class CurationFileInfo(
    val kind: String,
    val name: String,
    val sha256: String,
)

/** An installed file's content hash and where it is. */
internal data class InstalledFile(
    val sha256: String,
    val ref: Ref,
)

/** The Retool files data packs installed, each a row naming the decompressed file the app reads. */
class CurationFiles(
    db: RomnibusDatabase,
    private val clock: Clock,
) {
    private val queries = db.curationQueries

    fun installed(): List<CurationFileInfo> = queries.installed(::CurationFileInfo).executeAsList()

    /** Records [ref] as the file of [kind] named [name], replacing what was there. */
    fun put(
        kind: String,
        name: String,
        sha256: String,
        ref: Ref,
    ) = queries.put(kind, name, sha256, ref.id, clock.millis())

    fun refOf(
        kind: String,
        name: String,
    ): Ref? = find(kind, name)?.ref

    internal fun find(
        kind: String,
        name: String,
    ): InstalledFile? = queries.find(kind, name) { sha256, ref -> InstalledFile(sha256, Ref(ref)) }.executeAsOneOrNull()

    /** Every file a row names. */
    internal fun refs(): Set<Ref> =
        queries
            .refs()
            .executeAsList()
            .map(::Ref)
            .toSet()
}
