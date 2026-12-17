package io.github.theprismsystem.romnibus.core.storage

import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.channels.Channels
import java.nio.channels.FileChannel
import java.nio.channels.SeekableByteChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.TRUNCATE_EXISTING
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.BasicFileAttributes
import java.util.stream.Collectors

/**
 * Storage on raw file system paths, used when Romnibus has all-files access and on desktop.
 * [volumeOf] names the volume a path is on; a move between volumes isn't done in place. The
 * default is the device id, which differs between any two mounts.
 */
class PathStorage(
    private val volumeOf: (Path) -> String = ::deviceOf,
) : Storage {
    override fun list(dir: Ref): List<Entry> =
        Files.list(dir.path()).use { paths -> paths.map { it.entry() }.collect(Collectors.toList()) }

    override fun stat(ref: Ref): Entry? =
        try {
            ref.path().entry()
        } catch (_: NoSuchFileException) {
            null
        }

    override fun child(
        dir: Ref,
        name: String,
    ): Ref? = dir.resolve(name).takeIf { it.exists() }?.ref()

    override fun openRead(ref: Ref): InputStream = Files.newInputStream(ref.path())

    override fun openChannel(ref: Ref): SeekableByteChannel = Files.newByteChannel(ref.path(), READ)

    override fun openWrite(ref: Ref): OutputStream =
        SyncedOutputStream(FileChannel.open(ref.path(), WRITE, TRUNCATE_EXISTING))

    override fun create(
        dir: Ref,
        name: String,
    ): Ref =
        try {
            Files.createFile(dir.resolve(name)).ref()
        } catch (e: FileAlreadyExistsException) {
            throw TargetExistsException(name, e)
        }

    override fun createDirectory(
        dir: Ref,
        name: String,
    ): Ref =
        try {
            Files.createDirectory(dir.resolve(name)).ref().also { syncDirectory(dir.path()) }
        } catch (e: FileAlreadyExistsException) {
            throw TargetExistsException(name, e)
        }

    override fun rename(
        dir: Ref,
        name: String,
        newName: String,
    ): Ref {
        val from = dir.resolve(name)
        if (!from.exists()) throw NotFoundException(name)
        return moveInPlace(from, dir.resolve(newName))
    }

    override fun move(
        fromDir: Ref,
        name: String,
        toDir: Ref,
    ): Ref {
        val from = fromDir.resolve(name)
        if (!from.exists()) throw NotFoundException(name)
        if (volumeOf(fromDir.path()) != volumeOf(toDir.path())) {
            throw CrossVolumeException("$name can't move from ${fromDir.id} to ${toDir.id} in place")
        }
        return moveInPlace(from, toDir.resolve(name))
    }

    override fun delete(
        dir: Ref,
        name: String,
    ): Boolean = Files.deleteIfExists(dir.resolve(name))

    override fun volumeId(ref: Ref): String = volumeOf(ref.path())

    override fun freeBytes(dir: Ref): Long = Files.getFileStore(dir.path()).usableSpace

    // An atomic move replaces an existing target on Linux, so the target is checked first. A
    // file created in the gap between the check and the move would still be replaced; Romnibus
    // is the only writer it guards against.
    private fun moveInPlace(
        from: Path,
        to: Path,
    ): Ref {
        if (to.exists()) throw TargetExistsException(to.fileName.toString())
        val moved =
            try {
                Files.move(from, to, ATOMIC_MOVE)
            } catch (e: AtomicMoveNotSupportedException) {
                throw CrossVolumeException("${from.fileName} can't move to ${to.parent} in place", e)
            }
        syncDirectory(to.parent)
        if (from.parent != to.parent) syncDirectory(from.parent)
        return moved.ref()
    }

    private fun Ref.path(): Path = Paths.get(id)

    private fun Ref.resolve(name: String): Path = path().resolve(checkName(name))

    private fun Path.ref() = Ref(toString())

    // Files.exists answers false when it can't tell, such as on a permission error, which would
    // read as "already gone". Only a missing file is missing.
    private fun Path.exists(): Boolean =
        try {
            Files.readAttributes(this, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            true
        } catch (_: NoSuchFileException) {
            false
        }

    private fun Path.entry(): Entry {
        val attributes = Files.readAttributes(this, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        return Entry(
            ref = ref(),
            name = fileName.toString(),
            isDirectory = attributes.isDirectory,
            size = attributes.size(),
            modifiedMillis = attributes.lastModifiedTime().toMillis(),
            fileKey = attributes.fileKey()?.toString(),
        )
    }
}

private fun deviceOf(path: Path): String = Files.getAttribute(path, "unix:dev", NOFOLLOW_LINKS).toString()

// Makes a rename or a new directory survive power loss. Some file systems, FUSE among them,
// can't sync a directory; the change then waits for the kernel's own write-back.
private fun syncDirectory(dir: Path) {
    try {
        FileChannel.open(dir, READ).use { it.force(true) }
    } catch (_: IOException) {
        // Best effort, as above.
    }
}

/** Flushes the file's bytes to the device on close, so a verified copy survives power loss. */
private class SyncedOutputStream(
    private val channel: FileChannel,
) : FilterOutputStream(Channels.newOutputStream(channel)) {
    private var closed = false

    override fun write(
        b: ByteArray,
        off: Int,
        len: Int,
    ) = out.write(b, off, len)

    override fun close() {
        if (closed) return
        closed = true
        try {
            out.flush()
            channel.force(true)
        } finally {
            out.close()
        }
    }
}
