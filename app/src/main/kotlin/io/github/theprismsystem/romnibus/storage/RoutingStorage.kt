package io.github.theprismsystem.romnibus.storage

import io.github.theprismsystem.romnibus.core.storage.CrossVolumeException
import io.github.theprismsystem.romnibus.core.storage.Entry
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import java.io.InputStream
import java.io.OutputStream
import java.nio.channels.SeekableByteChannel

/** Sends a document URI (`content://`) to [documents] and any file system path to [paths]. */
class RoutingStorage(
    private val paths: Storage,
    private val documents: Storage,
) : Storage {
    private fun backend(ref: Ref): Storage = if (ref.id.startsWith("content://")) documents else paths

    override fun list(dir: Ref): List<Entry> = backend(dir).list(dir)

    override fun stat(ref: Ref): Entry? = backend(ref).stat(ref)

    override fun child(
        dir: Ref,
        name: String,
    ): Ref? = backend(dir).child(dir, name)

    override fun openRead(ref: Ref): InputStream = backend(ref).openRead(ref)

    override fun openChannel(ref: Ref): SeekableByteChannel = backend(ref).openChannel(ref)

    override fun openWrite(ref: Ref): OutputStream = backend(ref).openWrite(ref)

    override fun create(
        dir: Ref,
        name: String,
    ): Ref = backend(dir).create(dir, name)

    override fun createDirectory(
        dir: Ref,
        name: String,
    ): Ref = backend(dir).createDirectory(dir, name)

    override fun rename(
        dir: Ref,
        name: String,
        newName: String,
    ): Ref = backend(dir).rename(dir, name, newName)

    override fun move(
        fromDir: Ref,
        name: String,
        toDir: Ref,
    ): Ref {
        val backend = backend(fromDir)
        if (backend !== backend(toDir)) {
            throw CrossVolumeException("$name can't move between a folder path and a document tree in place")
        }
        return backend.move(fromDir, name, toDir)
    }

    override fun delete(
        dir: Ref,
        name: String,
    ): Boolean = backend(dir).delete(dir, name)

    override fun volumeId(ref: Ref): String = backend(ref).volumeId(ref)

    override fun freeBytes(dir: Ref): Long? = backend(dir).freeBytes(dir)
}
