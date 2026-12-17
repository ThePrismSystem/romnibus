package io.github.theprismsystem.romnibus.storage

import android.database.Cursor
import android.database.MatrixCursor
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import io.github.theprismsystem.romnibus.DeviceOnly
import java.io.File
import java.io.FileNotFoundException

/**
 * A documents provider for tests, with two roots, `a` and `b`, served from
 * `filesDir/testdocuments`. Document ids are `<root>:<relative path>`. It behaves like
 * ExternalStorageProvider on casefolded internal storage or a FAT SD card: names are taken
 * whatever their case, a create or rename onto a taken name gets `name (1)`, characters FAT
 * can't hold become `_`, a move onto a taken name fails, and a directory is deleted with
 * everything in it.
 */
@DeviceOnly
class TestDocumentsProvider : DocumentsProvider() {
    private val base by lazy {
        File(checkNotNull(context).filesDir, "testdocuments").canonicalFile.also { base ->
            ROOTS.forEach { File(base, it).mkdirs() }
        }
    }

    override fun onCreate(): Boolean = true

    override fun queryRoots(projection: Array<String>?): Cursor =
        MatrixCursor(projection ?: ROOT_COLUMNS).apply {
            for (root in ROOTS) {
                val dir = File(base, root)
                newRow()
                    .add(Root.COLUMN_ROOT_ID, root)
                    .add(Root.COLUMN_DOCUMENT_ID, "$root:")
                    .add(Root.COLUMN_TITLE, root)
                    .add(Root.COLUMN_FLAGS, Root.FLAG_SUPPORTS_CREATE or Root.FLAG_SUPPORTS_IS_CHILD)
                    .add(Root.COLUMN_AVAILABLE_BYTES, StatFs(dir.path).availableBytes)
            }
        }

    override fun queryDocument(
        documentId: String,
        projection: Array<String>?,
    ): Cursor = MatrixCursor(projection ?: DOCUMENT_COLUMNS).apply { addDocument(documentId, existing(documentId)) }

    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<String>?,
        sortOrder: String?,
    ): Cursor =
        MatrixCursor(projection ?: DOCUMENT_COLUMNS).apply {
            existing(parentDocumentId).listFiles()?.forEach { child ->
                repeat(if (listTwice) 2 else 1) { addDocument(idOf(child), child) }
            }
            listingExtra?.let { key -> extras = Bundle().apply { putBoolean(key, true) } }
        }

    override fun openDocument(
        documentId: String,
        mode: String,
        signal: CancellationSignal?,
    ): ParcelFileDescriptor = ParcelFileDescriptor.open(existing(documentId), ParcelFileDescriptor.parseMode(mode))

    override fun createDocument(
        parentDocumentId: String,
        mimeType: String,
        displayName: String,
    ): String {
        val file = unique(existing(parentDocumentId), displayName)
        val made = if (mimeType == Document.MIME_TYPE_DIR) file.mkdir() else file.createNewFile()
        check(made) { "couldn't create $displayName" }
        return idOf(file)
    }

    override fun renameDocument(
        documentId: String,
        displayName: String,
    ): String {
        val before = existing(documentId)
        val after = unique(checkNotNull(before.parentFile), displayName)
        check(before.renameTo(after)) { "couldn't rename to $displayName" }
        return idOf(after)
    }

    override fun moveDocument(
        sourceDocumentId: String,
        sourceParentDocumentId: String,
        targetParentDocumentId: String,
    ): String {
        val before = existing(sourceDocumentId)
        val target = existing(targetParentDocumentId)
        check(
            !taken(target, before.name) && before.renameTo(File(target, before.name)),
        ) { "couldn't move ${before.name}" }
        return idOf(File(target, before.name))
    }

    override fun deleteDocument(documentId: String) {
        check(existing(documentId).deleteRecursively()) { "couldn't delete $documentId" }
    }

    override fun isChildDocument(
        parentDocumentId: String,
        documentId: String,
    ): Boolean =
        documentId == parentDocumentId ||
            documentId.startsWith(if (parentDocumentId.endsWith(":")) parentDocumentId else "$parentDocumentId/")

    private fun fileOf(documentId: String): File {
        val root = File(base, documentId.substringBefore(':')).canonicalFile
        val file = File(root, documentId.substringAfter(':')).canonicalFile
        require(root.name in ROOTS && file.startsWith(root)) { "$documentId isn't in a root" }
        return file
    }

    private fun existing(documentId: String): File =
        fileOf(documentId).takeIf { it.exists() } ?: throw FileNotFoundException(documentId)

    private fun idOf(file: File): String {
        val relative = file.relativeTo(base).path
        return relative.substringBefore('/') + ":" + relative.substringAfter('/', "")
    }

    private fun taken(
        dir: File,
        name: String,
    ) = dir.list().orEmpty().any { it.equals(name, ignoreCase = true) }

    private fun unique(
        dir: File,
        name: String,
    ): File {
        val safe = name.map { if (it in FAT_INVALID || it < ' ') '_' else it }.joinToString("")
        val dot = safe.lastIndexOf('.').takeIf { it > 0 } ?: safe.length
        return generateSequence(0) { it + 1 }
            .map { n -> if (n == 0) safe else "${safe.take(dot)} ($n)${safe.drop(dot)}" }
            .first { !taken(dir, it) }
            .let { File(dir, it) }
    }

    private fun MatrixCursor.addDocument(
        documentId: String,
        file: File,
    ) {
        val flags =
            if (file.isDirectory) {
                Document.FLAG_DIR_SUPPORTS_CREATE or Document.FLAG_SUPPORTS_DELETE or
                    Document.FLAG_SUPPORTS_RENAME or Document.FLAG_SUPPORTS_MOVE
            } else {
                Document.FLAG_SUPPORTS_WRITE or Document.FLAG_SUPPORTS_DELETE or
                    Document.FLAG_SUPPORTS_RENAME or Document.FLAG_SUPPORTS_MOVE
            }
        newRow()
            .add(Document.COLUMN_DOCUMENT_ID, documentId)
            .add(Document.COLUMN_DISPLAY_NAME, file.name)
            .add(
                Document.COLUMN_MIME_TYPE,
                if (file.isDirectory) Document.MIME_TYPE_DIR else "application/octet-stream",
            ).add(Document.COLUMN_SIZE, if (file.isDirectory) null else file.length())
            .add(Document.COLUMN_LAST_MODIFIED, file.lastModified())
            .add(Document.COLUMN_FLAGS, flags)
    }

    companion object {
        /** Tests set this to a cursor extra key, such as EXTRA_LOADING, for listings to carry. */
        @Volatile
        var listingExtra: String? = null

        /** Tests set this to list every child twice, as a provider holding two files with one name does. */
        @Volatile
        var listTwice = false

        private const val FAT_INVALID = "\"*/:<>?\\|"
        private val ROOTS = listOf("a", "b")
        private val ROOT_COLUMNS =
            arrayOf(
                Root.COLUMN_ROOT_ID,
                Root.COLUMN_DOCUMENT_ID,
                Root.COLUMN_TITLE,
                Root.COLUMN_FLAGS,
                Root.COLUMN_AVAILABLE_BYTES,
            )
        private val DOCUMENT_COLUMNS =
            arrayOf(
                Document.COLUMN_DOCUMENT_ID,
                Document.COLUMN_DISPLAY_NAME,
                Document.COLUMN_MIME_TYPE,
                Document.COLUMN_SIZE,
                Document.COLUMN_LAST_MODIFIED,
                Document.COLUMN_FLAGS,
            )
    }
}
