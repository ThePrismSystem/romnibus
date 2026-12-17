package io.github.theprismsystem.romnibus.core.library

import io.github.theprismsystem.romnibus.core.db.File_identity
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.disc.DiscMatch
import io.github.theprismsystem.romnibus.core.hash.AltKind
import io.github.theprismsystem.romnibus.core.identify.ArcadeMatch
import io.github.theprismsystem.romnibus.core.identify.Identity
import io.github.theprismsystem.romnibus.core.identify.Misfile
import kotlinx.serialization.json.Json

/** The JSON stored in library columns. Later releases add fields, so unknown keys are skipped when reading. */
internal val LibraryJson =
    Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

/** What each file was identified as; a file's identity is replaced each time it's identified. */
class FileIdentities internal constructor(
    db: RomnibusDatabase,
) {
    private val queries = db.libraryQueries

    fun set(
        fileId: Long,
        identity: Identity,
    ) = with(identity) {
        queries.setIdentity(
            fileId,
            kind,
            datGame,
            datRom,
            exactContent,
            altKind?.let { LibraryJson.encodeToString(AltKind.serializer(), it) },
            misfile?.targetFolder,
            misfile?.reason,
            arcade?.let { LibraryJson.encodeToString(ArcadeMatch.serializer(), it) },
            disc?.let { LibraryJson.encodeToString(DiscMatch.serializer(), it) },
        )
    }

    /** Replaces every stored identity with [identities], by file id, at once. */
    fun replaceAll(identities: Map<Long, Identity>) =
        queries.transaction {
            queries.deleteIdentities()
            identities.forEach { (id, identity) -> set(id, identity) }
        }

    fun get(fileId: Long): Identity? = queries.identity(fileId).executeAsOneOrNull()?.let(::toIdentity)

    private fun toIdentity(row: File_identity) =
        with(row) {
            Identity(
                kind = kind,
                datGame = dat_game,
                datRom = dat_rom,
                exactContent = exact,
                altKind = alt?.let { LibraryJson.decodeFromString(AltKind.serializer(), it) },
                misfile = misfile_folder?.let { folder -> misfile_reason?.let { Misfile(folder, it) } },
                arcade = arcade?.let { LibraryJson.decodeFromString(ArcadeMatch.serializer(), it) },
                disc = disc?.let { LibraryJson.decodeFromString(DiscMatch.serializer(), it) },
            )
        }
}
