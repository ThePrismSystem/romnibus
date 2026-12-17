package io.github.theprismsystem.romnibus.storage

import android.database.Cursor
import android.database.MatrixCursor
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
 * `filesDir/testdocuments`. Document ids are `<root>:<relative path>`. Like
 * ExternalStorageProvider, it gives a create or rename onto a taken name the name `name (1)`,
 * and deletes a directory with everything in it.
 */
@DeviceOnly
class TestDocumentsProvider : DocumentsProvider() {
    private val base by lazy {
        File(checkNotNull(context).filesDir, "testdocuments").also { base -> ROOTS.forEach { File(base, it).mkdirs() } }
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
            existing(parentDocumentId).listFiles()?.forEach { addDocument(idOf(it), it) }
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
        val after = File(existing(targetParentDocumentId), before.name)
        check(!after.exists() && before.renameTo(after)) { "couldn't move ${before.name}" }
        return idOf(after)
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
        val root = documentId.substringBefore(':')
        require(root in ROOTS) { "no root $root" }
        return File(File(base, root), documentId.substringAfter(':'))
    }

    private fun existing(documentId: String): File =
        fileOf(documentId).takeIf { it.exists() } ?: throw FileNotFoundException(documentId)

    private fun idOf(file: File): String {
        val relative = file.relativeTo(base).path
        return relative.substringBefore('/') + ":" + relative.substringAfter('/', "")
    }

    private fun unique(
        dir: File,
        name: String,
    ): File {
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        return generateSequence(0) { it + 1 }
            .map { n -> File(dir, if (n == 0) name else "${name.take(dot)} ($n)${name.drop(dot)}") }
            .first { !it.exists() }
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

    private companion object {
        val ROOTS = listOf("a", "b")
        val ROOT_COLUMNS =
            arrayOf(
                Root.COLUMN_ROOT_ID,
                Root.COLUMN_DOCUMENT_ID,
                Root.COLUMN_TITLE,
                Root.COLUMN_FLAGS,
                Root.COLUMN_AVAILABLE_BYTES,
            )
        val DOCUMENT_COLUMNS =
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
