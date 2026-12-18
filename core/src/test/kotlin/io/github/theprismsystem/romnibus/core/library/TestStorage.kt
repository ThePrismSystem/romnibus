package io.github.theprismsystem.romnibus.core.library

import io.github.theprismsystem.romnibus.core.storage.Entry
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import io.github.theprismsystem.romnibus.core.storage.StorageException
import java.io.InputStream
import java.nio.channels.SeekableByteChannel

/** Records every file opened, and can fail one listing or read, or hide file keys. */
internal class TestStorage(
    private val inner: Storage,
) : Storage by inner {
    val opened = mutableListOf<String>()
    val keys = mutableMapOf<String, String>()
    var failList: String? = null
    var failRead: String? = null

    /** Crashes, as a full database or a provider bug would, the second time this file is opened for reading. */
    var crashOnSecondRead: String? = null
    private val reads = mutableMapOf<String, Int>()
    var dropKeys = false

    /** Finds a child whatever its case, as FAT cards and Android's shared storage do. */
    var caseInsensitive = false

    /** Lists this folder as empty, as a provider does once its card is pulled, and from then on nothing exists. */
    var vanishOn: String? = null
    private var gone = false

    /** Runs while a folder is listed, as something else the app does at that moment. */
    var onList: (Ref) -> Unit = {}

    override fun list(dir: Ref): List<Entry> {
        onList(dir)
        if (failList?.let { dir.id.endsWith("/$it") } == true) throw StorageException("denied")
        if (vanishOn?.let { dir.id.endsWith("/$it") } == true) gone = true
        if (gone) return emptyList()
        return inner.list(dir).map(::rekey)
    }

    override fun stat(ref: Ref): Entry? = if (gone) null else inner.stat(ref)?.let(::rekey)

    override fun child(
        dir: Ref,
        name: String,
    ): Ref? =
        if (caseInsensitive) {
            inner.list(dir).firstOrNull { it.name.equals(name, ignoreCase = true) }?.ref
        } else {
            inner.child(dir, name)
        }

    override fun openRead(ref: Ref): InputStream {
        fail(ref)
        val count = reads.merge(ref.id, 1, Int::plus)
        if (count == 2 && crashOnSecondRead?.let { ref.id.endsWith("/$it") } == true) error("crashed")
        opened += ref.id
        return inner.openRead(ref)
    }

    override fun openChannel(ref: Ref): SeekableByteChannel {
        fail(ref)
        opened += ref.id
        return inner.openChannel(ref)
    }

    private fun fail(ref: Ref) {
        if (failRead?.let { ref.id.endsWith("/$it") } == true) throw StorageException("denied")
    }

    private fun rekey(entry: Entry): Entry {
        val key = keys.entries.firstOrNull { entry.ref.id.endsWith("/${it.key}") }?.value
        return when {
            dropKeys -> entry.copy(fileKey = null)
            key != null -> entry.copy(fileKey = key)
            else -> entry
        }
    }
}
