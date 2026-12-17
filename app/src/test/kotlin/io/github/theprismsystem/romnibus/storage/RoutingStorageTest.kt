package io.github.theprismsystem.romnibus.storage

import io.github.theprismsystem.romnibus.core.storage.CrossVolumeException
import io.github.theprismsystem.romnibus.core.storage.Entry
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RoutingStorageTest {
    /** Records the name of every call it gets. */
    private class Recording : Storage {
        val calls = mutableListOf<String>()

        private fun <T> record(
            call: String,
            result: T,
        ): T {
            calls += call
            return result
        }

        override fun list(dir: Ref): List<Entry> = record("list", emptyList())

        override fun stat(ref: Ref): Entry? = record("stat", null)

        override fun child(
            dir: Ref,
            name: String,
        ): Ref? = record("child", null)

        override fun openRead(ref: Ref): InputStream = record("openRead", ByteArrayInputStream(ByteArray(0)))

        override fun openChannel(ref: Ref): SeekableByteChannel = record("openChannel", EmptyChannel)

        override fun openWrite(ref: Ref): OutputStream = record("openWrite", ByteArrayOutputStream())

        override fun create(
            dir: Ref,
            name: String,
        ): Ref = record("create", dir)

        override fun createDirectory(
            dir: Ref,
            name: String,
        ): Ref = record("createDirectory", dir)

        override fun rename(
            dir: Ref,
            name: String,
            newName: String,
        ): Ref = record("rename", dir)

        override fun move(
            fromDir: Ref,
            name: String,
            toDir: Ref,
        ): Ref = record("move", toDir)

        override fun delete(
            dir: Ref,
            name: String,
        ): Boolean = record("delete", true)

        override fun volumeId(ref: Ref): String = record("volumeId", "v")

        override fun freeBytes(dir: Ref): Long? = record("freeBytes", null)
    }

    private object EmptyChannel : SeekableByteChannel {
        override fun read(dst: ByteBuffer) = -1

        override fun write(src: ByteBuffer) = 0

        override fun position() = 0L

        override fun position(newPosition: Long) = this

        override fun size() = 0L

        override fun truncate(size: Long) = this

        override fun isOpen() = true

        override fun close() = Unit
    }

    private val paths = Recording()
    private val documents = Recording()
    private val routing = RoutingStorage(paths, documents)

    private fun Storage.everyCall(ref: Ref) {
        list(ref)
        stat(ref)
        child(ref, "a.bin")
        openRead(ref)
        openChannel(ref)
        openWrite(ref)
        create(ref, "a.bin")
        createDirectory(ref, "disc")
        rename(ref, "a.bin", "b.bin")
        move(ref, "a.bin", ref)
        delete(ref, "a.bin")
        volumeId(ref)
        freeBytes(ref)
    }

    private val allCalls =
        listOf(
            "list",
            "stat",
            "child",
            "openRead",
            "openChannel",
            "openWrite",
            "create",
            "createDirectory",
            "rename",
            "move",
            "delete",
            "volumeId",
            "freeBytes",
        )

    @Test
    fun contentUrisGoToDocumentsAndPathsGoToPaths() {
        routing.everyCall(
            Ref("content://com.android.externalstorage.documents/tree/primary%3ARoms/document/primary%3ARoms"),
        )
        assertEquals(allCalls, documents.calls)
        assertEquals(emptyList(), paths.calls)

        routing.everyCall(Ref("/storage/emulated/0/Roms"))
        assertEquals(allCalls, paths.calls)
        assertEquals(allCalls, documents.calls)
    }

    @Test
    fun aMoveBetweenBackendsIsCrossVolume() {
        val document =
            Ref("content://com.android.externalstorage.documents/tree/primary%3ARoms/document/primary%3ARoms")
        val path = Ref("/storage/emulated/0/Roms")

        assertFailsWith<CrossVolumeException> { routing.move(document, "a.bin", path) }
        assertFailsWith<CrossVolumeException> { routing.move(path, "a.bin", document) }
        assertEquals(emptyList(), documents.calls)
        assertEquals(emptyList(), paths.calls)
    }
}
