package io.github.theprismsystem.romnibus.core.storage

import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.util.UUID
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

class PathStorageTest : StorageContract() {
    @get:Rule
    val tmp = TemporaryFolder()

    private val root: Path by lazy { tmp.root.toPath() }

    // One temp folder stands in for two volumes: anything under b/ counts as volume B.
    override val storage: Storage by lazy {
        PathStorage(volumeOf = { if (it.startsWith(root.resolve("b"))) "B" else "A" })
    }

    override fun newDir(): Ref = newDirUnder("a")

    override fun newDirOnOtherVolume(): Ref = newDirUnder("b")

    private fun newDirUnder(volume: String): Ref =
        Ref(Files.createDirectories(root.resolve(volume).resolve(UUID.randomUUID().toString())).toString())

    // /dev/shm and /run/lock are separate tmpfs mounts on Ubuntu, both named "tmpfs", like
    // internal storage and an SD card that are both FUSE mounts on Android.
    private val otherFileSystem: Path by lazy {
        Files.createDirectories(Path.of("/dev/shm", "romnibus-${UUID.randomUUID()}"))
    }
    private val thirdFileSystem: Path by lazy {
        Files.createDirectories(Path.of("/run/lock", "romnibus-${UUID.randomUUID()}"))
    }

    @After
    fun removeOtherFileSystems() {
        otherFileSystem.toFile().deleteRecursively()
        thirdFileSystem.toFile().deleteRecursively()
    }

    @Test
    fun theDefaultVolumeTellsFileSystemsWithTheSameNameApart() {
        val default = PathStorage()
        val shm = Ref(otherFileSystem.toString())
        val lock = Ref(thirdFileSystem.toString())

        assertEquals(default.volumeId(newDir()), default.volumeId(newDir()))
        assertNotEquals(default.volumeId(shm), default.volumeId(lock))
    }

    @Test
    fun aMoveBetweenFileSystemsIsCrossVolumeEvenWhenVolumeOfMissesIt() {
        val sameForAll = PathStorage(volumeOf = { "A" })
        val from = newDir()
        write(from, "a.bin", byteArrayOf(1, 2, 3))

        assertFailsWith<CrossVolumeException> { sameForAll.move(from, "a.bin", Ref(otherFileSystem.toString())) }
        assertContentEquals(byteArrayOf(1, 2, 3), read(assertNotNull(storage.child(from, "a.bin"))))
    }

    @Test
    fun aFileThatCantBeCheckedIsAnErrorNotMissing() {
        val dir = newDir()
        write(dir, "a.bin", byteArrayOf(1))
        val path = Path.of(dir.id)
        Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"))
        try {
            assertFailsWith<IOException> { storage.child(dir, "a.bin") }
            assertFailsWith<IOException> { storage.rename(dir, "a.bin", "b.bin") }
        } finally {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rwx------"))
        }
    }
}
