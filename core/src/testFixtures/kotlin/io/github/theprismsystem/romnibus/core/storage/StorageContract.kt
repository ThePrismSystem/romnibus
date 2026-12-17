package io.github.theprismsystem.romnibus.core.storage

import java.io.IOException
import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Behaviour every [Storage] backend shares. Each backend's test extends this class. */
abstract class StorageContract {
    protected abstract val storage: Storage

    /** A new, empty directory on volume A. */
    protected abstract fun newDir(): Ref

    /** A new, empty directory on volume B, which is not volume A. */
    protected abstract fun newDirOnOtherVolume(): Ref

    protected fun write(
        dir: Ref,
        name: String,
        bytes: ByteArray,
    ): Ref {
        val ref = storage.create(dir, name)
        storage.openWrite(ref).use { it.write(bytes) }
        return ref
    }

    protected fun read(ref: Ref): ByteArray = storage.openRead(ref).use { it.readBytes() }

    private fun bytes(
        size: Int,
        seed: Int = 0,
    ) = ByteArray(size) { ((it + seed) % PRIME).toByte() }

    private fun names(dir: Ref) = storage.list(dir).map { it.name }

    @Test
    fun listsFilesAndDirectoriesWithNameSizeAndKind() {
        val dir = newDir()
        write(dir, "game.bin", bytes(3))
        storage.createDirectory(dir, "disc")

        val entries = storage.list(dir).map { Triple(it.name, it.isDirectory, if (it.isDirectory) null else it.size) }

        assertEquals(setOf(Triple("game.bin", false, 3L), Triple("disc", true, null)), entries.toSet())
    }

    @Test
    fun statReturnsNullForAMissingFile() {
        val dir = newDir()
        val ref = write(dir, "a.bin", bytes(1))
        storage.delete(dir, "a.bin")

        assertNull(storage.stat(ref))
    }

    @Test
    fun childFindsAnEntryByExactNameAndNullOtherwise() {
        val dir = newDir()
        write(dir, "a.bin", bytes(1))

        val found = assertNotNull(storage.child(dir, "a.bin"))
        assertEquals("a.bin", storage.stat(found)?.name)
        assertNull(storage.child(dir, "b.bin"))
    }

    @Test
    fun writtenBytesReadBack() {
        val dir = newDir()
        val content = bytes(LARGE_FILE)
        val ref = write(dir, "large.bin", content)

        assertContentEquals(content, read(ref))
        assertEquals(LARGE_FILE.toLong(), storage.stat(ref)?.size)
    }

    @Test
    fun createFailsWhenTheNameIsTaken() {
        val dir = newDir()
        val content = bytes(5)
        val ref = write(dir, "a.bin", content)

        assertFailsWith<TargetExistsException> { storage.create(dir, "a.bin") }
        assertEquals(listOf("a.bin"), names(dir))
        assertContentEquals(content, read(ref))
    }

    @Test
    fun createDirectoryFailsWhenTheNameIsTaken() {
        val dir = newDir()
        storage.createDirectory(dir, "disc")

        assertFailsWith<TargetExistsException> { storage.createDirectory(dir, "disc") }
        assertEquals(listOf("disc"), names(dir))
    }

    @Test
    fun renameKeepsContent() {
        val dir = newDir()
        val content = bytes(7)
        write(dir, "a.bin", content)

        val renamed = storage.rename(dir, "a.bin", "b.bin")

        assertContentEquals(content, read(renamed))
        assertEquals(listOf("b.bin"), names(dir))
    }

    @Test
    fun aFileKeyIsStableAcrossARenameWhenThereIsOne() {
        val dir = newDir()
        val key = storage.stat(write(dir, "a.bin", bytes(3)))?.fileKey
        val renamed = storage.rename(dir, "a.bin", "b.bin")
        assertEquals(key, storage.stat(renamed)?.fileKey)
        assertEquals(key, storage.list(dir).single().fileKey)
    }

    @Test
    fun renameFailsWhenTheTargetExistsAndLeavesBothFiles() {
        val dir = newDir()
        val first = bytes(4, seed = 1)
        val second = bytes(4, seed = 2)
        write(dir, "a.bin", first)
        write(dir, "b.bin", second)

        assertFailsWith<TargetExistsException> { storage.rename(dir, "a.bin", "b.bin") }
        assertContentEquals(first, read(assertNotNull(storage.child(dir, "a.bin"))))
        assertContentEquals(second, read(assertNotNull(storage.child(dir, "b.bin"))))
    }

    @Test
    fun renameOfAMissingFileThrowsNotFound() {
        val dir = newDir()

        assertFailsWith<NotFoundException> { storage.rename(dir, "a.bin", "b.bin") }
    }

    @Test
    fun moveWithinAVolumeKeepsContent() {
        val from = newDir()
        val to = newDir()
        val content = bytes(9)
        write(from, "a.bin", content)

        val moved = storage.move(from, "a.bin", to)

        assertContentEquals(content, read(moved))
        assertEquals(emptyList(), names(from))
        assertEquals(listOf("a.bin"), names(to))
    }

    @Test
    fun moveFailsWhenTheTargetExists() {
        val from = newDir()
        val to = newDir()
        val moving = bytes(3, seed = 1)
        val staying = bytes(3, seed = 2)
        write(from, "a.bin", moving)
        write(to, "a.bin", staying)

        assertFailsWith<TargetExistsException> { storage.move(from, "a.bin", to) }
        assertContentEquals(moving, read(assertNotNull(storage.child(from, "a.bin"))))
        assertContentEquals(staying, read(assertNotNull(storage.child(to, "a.bin"))))
    }

    @Test
    fun moveOfAMissingFileThrowsNotFound() {
        assertFailsWith<NotFoundException> { storage.move(newDir(), "a.bin", newDir()) }
    }

    @Test
    fun moveAcrossVolumesThrowsCrossVolumeAndLeavesTheSource() {
        val from = newDir()
        val to = newDirOnOtherVolume()
        val content = bytes(6)
        write(from, "a.bin", content)

        assertFailsWith<CrossVolumeException> { storage.move(from, "a.bin", to) }
        assertContentEquals(content, read(assertNotNull(storage.child(from, "a.bin"))))
        assertEquals(emptyList(), names(to))
    }

    @Test
    fun deleteRemovesAFileAndReturnsFalseWhenAlreadyGone() {
        val dir = newDir()
        write(dir, "a.bin", bytes(2))

        assertTrue(storage.delete(dir, "a.bin"))
        assertEquals(emptyList(), names(dir))
        assertFalse(storage.delete(dir, "a.bin"))
    }

    @Test
    fun deleteRemovesAnEmptyDirectory() {
        val dir = newDir()
        storage.createDirectory(dir, "disc")

        assertTrue(storage.delete(dir, "disc"))
        assertEquals(emptyList(), names(dir))
    }

    @Test
    fun deleteRefusesANonEmptyDirectory() {
        val dir = newDir()
        val disc = storage.createDirectory(dir, "disc")
        val content = bytes(4)
        write(disc, "track.bin", content)

        assertFailsWith<IOException> { storage.delete(dir, "disc") }
        assertContentEquals(content, read(assertNotNull(storage.child(disc, "track.bin"))))
    }

    @Test
    fun namesThatAreNotASingleComponentAreRefused() {
        val dir = newDir()
        val content = bytes(3)
        write(dir, "a.bin", content)

        for (name in listOf("", ".", "..", "a/b", "/a.bin", "a\u0000.bin")) {
            assertFailsWith<InvalidNameException>(name) { storage.create(dir, name) }
            assertFailsWith<InvalidNameException>(name) { storage.createDirectory(dir, name) }
            assertFailsWith<InvalidNameException>(name) { storage.child(dir, name) }
            assertFailsWith<InvalidNameException>(name) { storage.delete(dir, name) }
            assertFailsWith<InvalidNameException>(name) { storage.rename(dir, "a.bin", name) }
            assertFailsWith<InvalidNameException>(name) { storage.move(dir, name, newDir()) }
        }
        assertEquals(listOf("a.bin"), names(dir))
        assertContentEquals(content, read(assertNotNull(storage.child(dir, "a.bin"))))
    }

    @Test
    fun channelReadsFromAnyPosition() {
        val content = bytes(100)
        val ref = write(newDir(), "seek.bin", content)
        storage.openChannel(ref).use { channel ->
            assertEquals(100, channel.size())
            channel.position(50)
            val read = ByteBuffer.allocate(10)
            while (read.hasRemaining() && channel.read(read) >= 0) continue
            assertContentEquals(content.copyOfRange(50, 60), read.array())
        }
    }

    @Test
    fun namesWithUnicodeAndPunctuationSurvive() {
        val from = newDir()
        val to = newDir()
        val content = bytes(11)
        write(from, UNUSUAL_NAME, content)
        assertEquals(listOf(UNUSUAL_NAME), names(from))

        storage.rename(from, UNUSUAL_NAME, UNUSUAL_RENAME)
        assertEquals(listOf(UNUSUAL_RENAME), names(from))

        val moved = storage.move(from, UNUSUAL_RENAME, to)
        assertEquals(listOf(UNUSUAL_RENAME), names(to))
        assertEquals(UNUSUAL_RENAME, storage.stat(moved)?.name)
        assertContentEquals(content, read(assertNotNull(storage.child(to, UNUSUAL_RENAME))))
    }

    @Test
    fun aNameOf255BytesSurvives() {
        val name = "é".repeat(126) + "abc"
        assertEquals(NAME_MAX_BYTES, name.toByteArray(Charsets.UTF_8).size)
        val dir = newDir()
        val content = bytes(8)

        val ref = write(dir, name, content)

        assertEquals(listOf(name), names(dir))
        assertContentEquals(content, read(ref))
    }

    @Test
    fun volumeIdMatchesWithinAVolumeAndDiffersAcross() {
        val a = newDir()
        val b = newDir()
        val c = newDirOnOtherVolume()

        assertEquals(storage.volumeId(a), storage.volumeId(b))
        assertNotEquals(storage.volumeId(a), storage.volumeId(c))
    }

    @Test
    fun freeBytesIsPositiveOrUnknown() {
        val free = storage.freeBytes(newDir())

        assertTrue(free == null || free > 0, "freeBytes was $free")
    }

    private companion object {
        const val PRIME = 251
        const val LARGE_FILE = 200_000
        const val NAME_MAX_BYTES = 255
        const val UNUSUAL_NAME = "Pokémon - Edición Oro (Spain) [!] & Co #1 'β'.gbc"
        const val UNUSUAL_RENAME = "ポケットモンスター 金 (Japan) (Rev 1) {v1.1} %20 ~ 50%.gbc"
    }
}
