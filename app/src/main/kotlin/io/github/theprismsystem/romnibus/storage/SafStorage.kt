package io.github.theprismsystem.romnibus.storage

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import androidx.core.net.toUri
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.core.storage.CrossVolumeException
import io.github.theprismsystem.romnibus.core.storage.Entry
import io.github.theprismsystem.romnibus.core.storage.NotFoundException
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import io.github.theprismsystem.romnibus.core.storage.StorageException
import io.github.theprismsystem.romnibus.core.storage.TargetExistsException
import io.github.theprismsystem.romnibus.core.storage.checkName
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.channels.SeekableByteChannel
import java.text.Normalizer
import java.util.Locale
import java.util.UUID

/**
 * Storage through the Storage Access Framework, for folders the user granted with the system
 * picker. Every file and directory is a document URI inside its granted tree.
 */
@DeviceOnly
class SafStorage(
    private val resolver: ContentResolver,
) : Storage {
    override fun list(dir: Ref): List<Entry> {
        val uri = dir.uri()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(uri, DocumentsContract.getDocumentId(uri))
        val cursor = resolver.query(children, ENTRY_COLUMNS, null, null, null) ?: throw NotFoundException(dir.id)
        return cursor.use { rows ->
            // A cloud provider may answer before it has everything. A name missing from such a
            // listing doesn't mean the file is gone, so the listing is an error instead.
            if (rows.extras.getBoolean(DocumentsContract.EXTRA_LOADING) ||
                rows.extras.containsKey(DocumentsContract.EXTRA_ERROR)
            ) {
                throw StorageException("${dir.id} hasn't been listed in full")
            }
            generateSequence { if (rows.moveToNext()) rows.entry(uri) else null }.toList()
        }
    }

    override fun stat(ref: Ref): Entry? =
        resolver
            .query(
                ref.uri(),
                ENTRY_COLUMNS,
                null,
                null,
                null,
            )?.use { if (it.moveToFirst()) it.entry(ref.uri()) else null }

    override fun child(
        dir: Ref,
        name: String,
    ): Ref? = find(dir, name)?.ref

    override fun openRead(ref: Ref): InputStream =
        resolver.openInputStream(ref.uri()) ?: throw NotFoundException(ref.id)

    // Closing the channel closes the stream it came from, and the stream closes the descriptor.
    override fun openChannel(ref: Ref): SeekableByteChannel =
        ParcelFileDescriptor
            .AutoCloseInputStream(resolver.openFileDescriptor(ref.uri(), "r") ?: throw NotFoundException(ref.id))
            .channel

    override fun openWrite(ref: Ref): OutputStream =
        SyncedDescriptorStream(resolver.openFileDescriptor(ref.uri(), "wt") ?: throw NotFoundException(ref.id))

    override fun create(
        dir: Ref,
        name: String,
    ): Ref = createDocument(dir, name, FILE_MIME_TYPE)

    override fun createDirectory(
        dir: Ref,
        name: String,
    ): Ref = createDocument(dir, name, Document.MIME_TYPE_DIR)

    override fun rename(
        dir: Ref,
        name: String,
        newName: String,
    ): Ref {
        checkName(newName)
        val source = find(dir, name) ?: throw NotFoundException(name)
        val caseOnly = sameName(name, newName)
        if (!caseOnly && taken(dir, newName)) throw TargetExistsException(newName)
        // On casefolded storage a provider sees a rename that only changes case as a rename onto
        // a taken name, so that one goes through a temp name.
        val from = if (caseOnly) renameChecked(source.ref, name, ".romnibus-${UUID.randomUUID()}") else source.ref
        return renameChecked(from, name, newName)
    }

    override fun move(
        fromDir: Ref,
        name: String,
        toDir: Ref,
    ): Ref {
        val source = find(fromDir, name) ?: throw NotFoundException(name)
        if (volumeId(fromDir) != volumeId(toDir) || !supportsMove(source.ref)) {
            throw CrossVolumeException("$name can't move from ${fromDir.id} to ${toDir.id} in place")
        }
        if (taken(toDir, name)) throw TargetExistsException(name)
        val moved =
            DocumentsContract.moveDocument(resolver, source.ref.uri(), fromDir.uri(), toDir.uri())
                ?: throw StorageException("$name couldn't be moved")
        return Ref(moved.toString())
    }

    override fun delete(
        dir: Ref,
        name: String,
    ): Boolean {
        val entry = find(dir, name) ?: return false
        // ExternalStorageProvider deletes a directory with everything in it.
        if (entry.isDirectory && list(entry.ref).isNotEmpty()) throw StorageException("$name isn't empty")
        if (!DocumentsContract.deleteDocument(
                resolver,
                entry.ref.uri(),
            )
        ) {
            throw StorageException("$name couldn't be deleted")
        }
        return true
    }

    /** The provider and the tree's root, such as `primary` or an SD card's id in ExternalStorageProvider. */
    override fun volumeId(ref: Ref): String {
        val uri = ref.uri()
        return "${uri.authority}/${rootOf(uri)}"
    }

    // Only the system may query ExternalStorageProvider's roots, so free space is often unknown.
    override fun freeBytes(dir: Ref): Long? {
        val uri = dir.uri()
        val roots = DocumentsContract.buildRootsUri(checkNotNull(uri.authority))
        val cursor =
            try {
                resolver.query(roots, ROOT_COLUMNS, null, null, null)
            } catch (_: SecurityException) {
                null
            }
        return cursor?.use { rows ->
            generateSequence { if (rows.moveToNext()) rows else null }
                .firstOrNull { it.getString(0) == rootOf(uri) }
                ?.let { if (it.isNull(1)) null else it.getLong(1) }
        }
    }

    // Some providers, Drive among them, hold two files with one name. Picking one could check
    // one file and then delete the other, so a name listed twice is an error.
    private fun find(
        dir: Ref,
        name: String,
    ): Entry? {
        checkName(name)
        val matches = list(dir).filter { it.name == name }
        if (matches.size > 1) throw StorageException("${dir.id} lists $name more than once")
        return matches.singleOrNull()
    }

    /** Whether [name] is taken in [dir] as casefolded storage or a FAT card sees it. */
    private fun taken(
        dir: Ref,
        name: String,
    ): Boolean {
        checkName(name)
        return list(dir).any { sameName(it.name, name) }
    }

    // A provider may rewrite characters FAT can't hold, or pick "name (1)" for a name taken since
    // the check. Then the document goes back to [original] and the rename fails.
    private fun renameChecked(
        ref: Ref,
        original: String,
        wanted: String,
    ): Ref {
        val renamed =
            DocumentsContract.renameDocument(resolver, ref.uri(), wanted)
                ?: throw StorageException("$original couldn't be renamed")
        val landed = stat(Ref(renamed.toString()))?.name
        if (landed != wanted) {
            DocumentsContract.renameDocument(resolver, renamed, original)
            throw StorageException("$original wasn't renamed: the provider would have named it $landed, not $wanted")
        }
        return Ref(renamed.toString())
    }

    private fun createDocument(
        dir: Ref,
        name: String,
        mimeType: String,
    ): Ref {
        if (taken(dir, name)) throw TargetExistsException(name)
        val created =
            DocumentsContract.createDocument(resolver, dir.uri(), mimeType, name)
                ?: throw StorageException("$name couldn't be created")
        return requireNamed(created, name)
    }

    // A provider gives a name taken since the check another name, such as "a (1).bin", instead
    // of failing. That document is deleted again and the name counts as taken.
    private fun requireNamed(
        created: Uri,
        name: String,
    ): Ref {
        val ref = Ref(created.toString())
        if (stat(ref)?.name != name) {
            DocumentsContract.deleteDocument(resolver, created)
            throw TargetExistsException(name)
        }
        return ref
    }

    private fun supportsMove(ref: Ref): Boolean =
        resolver.query(ref.uri(), arrayOf(Document.COLUMN_FLAGS), null, null, null)?.use {
            it.moveToFirst() && it.getInt(0) and Document.FLAG_SUPPORTS_MOVE != 0
        } ?: false

    private fun rootOf(uri: Uri) = DocumentsContract.getTreeDocumentId(uri).substringBefore(':')

    private fun Ref.uri(): Uri = id.toUri()

    private fun Cursor.entry(tree: Uri): Entry {
        fun column(name: String) = getColumnIndexOrThrow(name)

        fun longOrZero(name: String) = if (isNull(column(name))) 0 else getLong(column(name))
        val id = getString(column(Document.COLUMN_DOCUMENT_ID))
        return Entry(
            ref = Ref(DocumentsContract.buildDocumentUriUsingTree(tree, id).toString()),
            name = getString(column(Document.COLUMN_DISPLAY_NAME)),
            isDirectory = getString(column(Document.COLUMN_MIME_TYPE)) == Document.MIME_TYPE_DIR,
            size = longOrZero(Document.COLUMN_SIZE),
            modifiedMillis = longOrZero(Document.COLUMN_LAST_MODIFIED),
        )
    }

    private companion object {
        const val FILE_MIME_TYPE = "application/octet-stream"
        val ENTRY_COLUMNS =
            arrayOf(
                Document.COLUMN_DOCUMENT_ID,
                Document.COLUMN_DISPLAY_NAME,
                Document.COLUMN_MIME_TYPE,
                Document.COLUMN_SIZE,
                Document.COLUMN_LAST_MODIFIED,
            )
        val ROOT_COLUMNS = arrayOf(Root.COLUMN_ROOT_ID, Root.COLUMN_AVAILABLE_BYTES)
    }
}

/** Flushes the file to the device on close, where the provider's descriptor allows it. */
@DeviceOnly
internal class SyncedDescriptorStream(
    private val descriptor: ParcelFileDescriptor,
) : FilterOutputStream(FileOutputStream(descriptor.fileDescriptor)) {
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
            try {
                Os.fsync(descriptor.fileDescriptor)
            } catch (e: ErrnoException) {
                // A pipe, as a cloud provider may hand out, can't be synced (EINVAL), and the
                // provider sees to durability. Any other failure, such as EIO from a failing SD
                // card, means the bytes may not be on it, so a later step mustn't delete the source.
                if (e.errno != OsConstants.EINVAL) throw IOException("the file couldn't be synced to the device", e)
            }
        } finally {
            descriptor.close()
        }
    }
}

// Casefolded internal storage and FAT SD cards treat names that differ only in case or Unicode
// form as one name.
private fun sameName(
    a: String,
    b: String,
) = fold(a) == fold(b)

private fun fold(name: String) = Normalizer.normalize(name, Normalizer.Form.NFC).lowercase(Locale.ROOT)
