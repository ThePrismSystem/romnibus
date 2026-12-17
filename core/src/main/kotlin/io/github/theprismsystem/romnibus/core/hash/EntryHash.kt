package io.github.theprismsystem.romnibus.core.hash
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** How the alternate hashes were made: with a header left out, or with an N64 dump put in `.z64` order. */
@Serializable
sealed interface AltKind {
    @Serializable
    @SerialName("headerless")
    data class Headerless(
        val rule: HeaderRule,
    ) : AltKind

    @Serializable
    @SerialName("n64_normalized")
    data object N64Normalized : AltKind
}

/** Hashes of the bytes a DAT describes, when they differ from the file's own bytes. */
@Serializable
data class AltHashes(
    val kind: AltKind,
    val size: Long,
    val hashes: Hashes,
)

/** One hashed ROM: a raw file or one entry of an archive. Hashes are null when a mode skips them. */
@Serializable
data class EntryHash(
    val name: String,
    val size: Long,
    val crc32: String?,
    val md5: String? = null,
    val sha1: String? = null,
    val alt: AltHashes? = null,
    /** The Game Boy header's CGB flag: 0x80 plays on both, 0xC0 only on a Game Boy Color. */
    val cgbFlag: Int? = null,
)
