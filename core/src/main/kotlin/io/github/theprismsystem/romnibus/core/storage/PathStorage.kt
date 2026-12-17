package io.github.theprismsystem.romnibus.core.storage

import java.io.InputStream
import java.io.OutputStream
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardOpenOption.TRUNCATE_EXISTING
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.BasicFileAttributes

/**
 * Storage on raw file system paths, used when Romnibus has all-files access and on desktop.
 * [volumeOf] names the volume a path is on; a move between volumes isn't done in place.
 */
class PathStorage(
    private val volumeOf: (Path) -> String = { Files.getFileStore(it).name() },
) : Storage {
    override fun list(dir: Ref): List<Entry> = Files.list(dir.path()).use { paths -> paths.map { it.entry() }.toList() }

    override fun stat(ref: Ref): Entry? =
        try {
            ref.path().entry()
        } catch (_: NoSuchFileException) {
            null
        }

    override fun child(
        dir: Ref,
        name: String,
    ): Ref? =
        dir
            .path()
            .resolve(name)
            .takeIf { it.exists() }
            ?.ref()

    override fun openRead(ref: Ref): InputStream = Files.newInputStream(ref.path())

    override fun openWrite(ref: Ref): OutputStream = Files.newOutputStream(ref.path(), WRITE, TRUNCATE_EXISTING)

    override fun create(
        dir: Ref,
        name: String,
    ): Ref =
        try {
            Files.createFile(dir.path().resolve(name)).ref()
        } catch (e: FileAlreadyExistsException) {
            throw TargetExistsException(name, e)
        }

    override fun createDirectory(
        dir: Ref,
        name: String,
    ): Ref =
        try {
            Files.createDirectory(dir.path().resolve(name)).ref()
        } catch (e: FileAlreadyExistsException) {
            throw TargetExistsException(name, e)
        }

    override fun rename(
        dir: Ref,
        name: String,
        newName: String,
    ): Ref {
        val from = dir.path().resolve(name)
        if (!from.exists()) throw NotFoundException(name)
        return moveInPlace(from, dir.path().resolve(newName))
    }

    override fun move(
        fromDir: Ref,
        name: String,
        toDir: Ref,
    ): Ref {
        val from = fromDir.path().resolve(name)
        if (!from.exists()) throw NotFoundException(name)
        if (volumeOf(fromDir.path()) != volumeOf(toDir.path())) {
            throw CrossVolumeException("$name can't move from ${fromDir.id} to ${toDir.id} in place")
        }
        return moveInPlace(from, toDir.path().resolve(name))
    }

    override fun delete(
        dir: Ref,
        name: String,
    ): Boolean = Files.deleteIfExists(dir.path().resolve(name))

    override fun volumeId(ref: Ref): String = volumeOf(ref.path())

    override fun freeBytes(dir: Ref): Long = Files.getFileStore(dir.path()).usableSpace

    // An atomic move replaces an existing target on Linux, so the target is checked first.
    private fun moveInPlace(
        from: Path,
        to: Path,
    ): Ref {
        if (to.exists()) throw TargetExistsException(to.fileName.toString())
        return Files.move(from, to, ATOMIC_MOVE).ref()
    }

    private fun Ref.path(): Path = Path.of(id)

    private fun Path.ref() = Ref(toString())

    private fun Path.exists() = Files.exists(this, NOFOLLOW_LINKS)

    private fun Path.entry(): Entry {
        val attributes = Files.readAttributes(this, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        return Entry(
            ref = ref(),
            name = fileName.toString(),
            isDirectory = attributes.isDirectory,
            size = attributes.size(),
            modifiedMillis = attributes.lastModifiedTime().toMillis(),
        )
    }
}
