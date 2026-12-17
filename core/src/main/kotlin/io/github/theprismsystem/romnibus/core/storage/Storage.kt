package io.github.theprismsystem.romnibus.core.storage

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** A file or directory as its backend names it: an absolute path, or a SAF document URI. */
@JvmInline
value class Ref(
    val id: String,
)

data class Entry(
    val ref: Ref,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val modifiedMillis: Long,
)

open class StorageException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

class TargetExistsException(
    name: String,
    cause: Throwable? = null,
) : StorageException("$name already exists", cause)

class NotFoundException(
    name: String,
) : StorageException("$name not found")

/** The backend can't move this in place: copy, verify and delete instead. */
class CrossVolumeException(
    message: String,
) : StorageException(message)

class VerificationException(
    message: String,
) : StorageException(message)

/**
 * Files and directories on one kind of storage. Changes name a file by its directory and
 * name, because a SAF document's URI can change when it's renamed.
 */
interface Storage {
    fun list(dir: Ref): List<Entry>

    /** The entry, or null when it's missing. */
    fun stat(ref: Ref): Entry?

    /** The entry named exactly [name] in [dir], or null when there's none. */
    fun child(
        dir: Ref,
        name: String,
    ): Ref?

    fun openRead(ref: Ref): InputStream

    /** Opens an existing file for writing, truncating it. */
    fun openWrite(ref: Ref): OutputStream

    /** Creates an empty file. Throws [TargetExistsException] when the name is taken. */
    fun create(
        dir: Ref,
        name: String,
    ): Ref

    /** Throws [TargetExistsException] when the name is taken. */
    fun createDirectory(
        dir: Ref,
        name: String,
    ): Ref

    /** Throws [NotFoundException] or [TargetExistsException]; never replaces a file. */
    fun rename(
        dir: Ref,
        name: String,
        newName: String,
    ): Ref

    /**
     * Moves without copying. Throws [NotFoundException], [TargetExistsException], or
     * [CrossVolumeException] when the backend can't move between these directories in place.
     */
    fun move(
        fromDir: Ref,
        name: String,
        toDir: Ref,
    ): Ref

    /** Deletes a file or an empty directory. Returns false when it was already gone. */
    fun delete(
        dir: Ref,
        name: String,
    ): Boolean

    fun volumeId(ref: Ref): String

    /** Space free for writing in [dir], or null when the backend can't tell. */
    fun freeBytes(dir: Ref): Long?
}
