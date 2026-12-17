package io.github.theprismsystem.romnibus.core.storage

import kotlinx.serialization.Serializable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.channels.SeekableByteChannel

/** A file or directory as its backend names it: an absolute path, or a SAF document URI. */
@Serializable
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
    /**
     * The file system's key for the file, such as its device and inode, which a move or rename within the volume
     * keeps. It's a hint, not proof: a FAT or exFAT card behind Android's FUSE layer can give a deleted file's number
     * to a new file after a remount. Null when the backend has none: a SAF document's id changes when it moves.
     */
    val fileKey: String? = null,
)

open class StorageException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

class TargetExistsException(
    name: String,
    cause: Throwable? = null,
) : StorageException("$name already exists", cause)

/** The name is empty, `.` or `..`, or holds a `/` or a NUL, so it isn't one entry in a directory. */
class InvalidNameException(
    name: String,
) : StorageException("\"$name\" isn't a single file name")

class NotFoundException(
    name: String,
) : StorageException("$name not found")

/** The backend can't move this in place: copy, verify and delete instead. */
class CrossVolumeException(
    message: String,
    cause: Throwable? = null,
) : StorageException(message, cause)

class VerificationException(
    message: String,
) : StorageException(message)

/** Returns [name] when it names one entry in a directory, and throws [InvalidNameException] otherwise. */
fun checkName(name: String): String {
    if (name in RESERVED_NAMES || name.any { it in SEPARATORS }) throw InvalidNameException(name)
    return name
}

private val RESERVED_NAMES = setOf("", ".", "..")
private val SEPARATORS = setOf('/', '\u0000')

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

    /** Opens a file for reading from any position, as zip and 7z archives need. */
    fun openChannel(ref: Ref): SeekableByteChannel

    /** Opens an existing file for writing, truncating it. Closing it flushes the bytes to the device. */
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
