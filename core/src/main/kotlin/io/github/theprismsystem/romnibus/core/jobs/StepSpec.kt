package io.github.theprismsystem.romnibus.core.jobs

import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.storage.Ref
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One step of a job, stored in the journal as JSON. The field names and `op` values are a
 * format that later releases must still read, so a change needs a migration.
 */
@Serializable
sealed interface StepSpec

/** Copies a file and verifies the copy by size and SHA-1 before it takes the target name. */
@Serializable
@SerialName("copy")
data class CopyStep(
    val sourceDir: Ref,
    val sourceName: String,
    val size: Long,
    val sha1: String,
    val targetDir: Ref,
    val targetName: String,
) : StepSpec

@Serializable
@SerialName("rename")
data class RenameStep(
    val dir: Ref,
    val from: String,
    val to: String,
) : StepSpec

/** A move within one volume. Moves between volumes are a copy step and a delete step. */
@Serializable
@SerialName("move")
data class MoveStep(
    val fromDir: Ref,
    val name: String,
    val toDir: Ref,
) : StepSpec

/**
 * Deletes a file, but only while it still has the size and SHA-1 it had when planned, and, when
 * the delete ends a move or a conversion, only while [copy] is still in place and matches.
 */
@Serializable
@SerialName("delete")
data class DeleteStep(
    val dir: Ref,
    val name: String,
    val size: Long,
    val sha1: String,
    val copy: FileCheck? = null,
) : StepSpec

/**
 * Downloads [url] into [dir] as [name], and only lets it take that name once it has [size] bytes and SHA-256 [sha256].
 */
@Serializable
@SerialName("download")
data class DownloadStep(
    val url: String,
    val size: Long,
    val sha256: String,
    val dir: Ref,
    val name: String,
) : StepSpec

/**
 * Imports the xz-compressed DAT [name] in [dir] as [datName], then deletes the file. [sha256] is the SHA-256 of the
 * DAT itself, which the import is stored and resumed under.
 */
@Serializable
@SerialName("import_dat")
data class ImportDatStep(
    val dir: Ref,
    val name: String,
    val sha256: String,
    val datName: String,
    val source: DatSource,
) : StepSpec

/**
 * Installs the Retool file of pack kind [kind] named [fileName] from the xz download [name] in [dir]: decompresses it
 * to `curation-<sha256>.json` beside the download, checks the result's SHA-256 is [sha256], records it as the file of
 * that kind and name, deletes the installed files no row names any more, and then the download.
 */
@Serializable
@SerialName("install_curation")
data class InstallCurationStep(
    val dir: Ref,
    val name: String,
    val sha256: String,
    val kind: String,
    val fileName: String,
) : StepSpec

/**
 * Walks the platform folder [folder] under the library root [root] (row [rootId]) for scan [scanId]: reuses the stored
 * hashes of files that haven't changed, hashes the rest and links disc tracks to their sheets.
 */
@Serializable
@SerialName("scan_folder")
data class ScanFolderStep(
    val scanId: Long,
    val rootId: Long,
    val root: Ref,
    val folder: String,
) : StepSpec

/** Ends scan [scanId]: deletes the rows its complete folder walks didn't see, then identifies the library. */
@Serializable
@SerialName("identify_library")
data class IdentifyStep(
    val scanId: Long,
) : StepSpec

/** A file that must exist with this size and SHA-1. */
@Serializable
data class FileCheck(
    val dir: Ref,
    val name: String,
    val size: Long,
    val sha1: String,
)

object StepSpecs {
    private val json = Json { classDiscriminator = "op" }

    fun encode(spec: StepSpec): String = json.encodeToString(StepSpec.serializer(), spec)

    fun decode(text: String): StepSpec = json.decodeFromString(StepSpec.serializer(), text)
}
