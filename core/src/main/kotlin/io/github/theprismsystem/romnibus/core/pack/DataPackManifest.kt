package io.github.theprismsystem.romnibus.core.pack

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.IOException

/**
 * A data pack's `manifest.json`: what was packed, from where, and the hashes that check each asset. The field names
 * are a format older app versions read, so a change that breaks them raises [format].
 */
@Serializable
data class DataPackManifest(
    val format: Int,
    val version: String,
    val sources: List<PackSource>,
    val files: List<PackFile>,
)

@Serializable
data class PackSource(
    val id: String,
    val url: String,
    val commit: String,
    val license: String,
)

/**
 * One packed file. [sha256] and [size] are the compressed asset's; [contentSha256] is the file's own bytes, which is
 * also the SHA-256 a DAT is stored under; [name] is the name the DAT is stored under.
 */
@Serializable
data class PackFile(
    val kind: String,
    val asset: String,
    val name: String,
    val version: String? = null,
    val source: String,
    val path: String,
    val size: Long,
    val sha256: String,
    @SerialName("content_sha256") val contentSha256: String,
    val games: Long,
)

open class DataPackException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

/** A pack made for a newer app: its manifest format is past what this version reads. */
class UnsupportedPackFormatException(
    val format: Int,
) : DataPackException("Data pack format $format needs a newer version of Romnibus")
