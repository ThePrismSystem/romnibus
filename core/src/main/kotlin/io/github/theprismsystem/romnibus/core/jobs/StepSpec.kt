package io.github.theprismsystem.romnibus.core.jobs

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
