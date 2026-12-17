package io.github.theprismsystem.romnibus.storage

import android.content.ComponentName
import android.content.pm.PackageManager
import android.provider.DocumentsContract
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import io.github.theprismsystem.romnibus.core.storage.StorageContract
import io.github.theprismsystem.romnibus.core.storage.StorageException
import io.github.theprismsystem.romnibus.core.storage.TargetExistsException
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull

/** The storage contract against SafStorage, on TestDocumentsProvider's two roots, a and b. */
@RunWith(AndroidJUnit4::class)
class SafStorageTest : StorageContract() {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val authority = "${context.packageName}.testdocuments"

    override val storage: Storage = SafStorage(context.contentResolver)

    @Before
    fun enableProvider() {
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, TestDocumentsProvider::class.java),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
    }

    // Disabled again, so the provider never shows in other apps' pickers on a debug build.
    @After
    fun cleanUp() {
        TestDocumentsProvider.listTwice = false
        TestDocumentsProvider.listingExtra = null
        listOf("a", "b").forEach { root ->
            File(context.filesDir, "testdocuments/$root").listFiles()?.forEach { it.deleteRecursively() }
        }
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, TestDocumentsProvider::class.java),
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
            PackageManager.DONT_KILL_APP,
        )
    }

    private fun listed(dir: Ref) = storage.list(dir).map { it.name }.sorted()

    private fun content(seed: Int) = ByteArray(5) { (it + seed).toByte() }

    private fun newDirIn(root: String): Ref {
        val tree = DocumentsContract.buildTreeDocumentUri(authority, "$root:")
        val rootDocument = DocumentsContract.buildDocumentUriUsingTree(tree, "$root:")
        val dir =
            DocumentsContract.createDocument(
                context.contentResolver,
                rootDocument,
                DocumentsContract.Document.MIME_TYPE_DIR,
                "test-${UUID.randomUUID()}",
            )
        return Ref(checkNotNull(dir).toString())
    }

    override fun newDir() = newDirIn("a")

    override fun newDirOnOtherVolume() = newDirIn("b")

    @Test
    fun createRefusesANameTakenInAnotherCase() {
        val dir = newDir()
        write(dir, "Mario.zip", content(1))

        assertFailsWith<TargetExistsException> { storage.create(dir, "mario.zip") }
        assertEquals(listOf("Mario.zip"), listed(dir))
    }

    @Test
    fun renameRefusesANameTakenInAnotherCase() {
        val dir = newDir()
        write(dir, "Mario.zip", content(1))
        write(dir, "other.zip", content(2))

        assertFailsWith<TargetExistsException> { storage.rename(dir, "other.zip", "mario.zip") }
        assertEquals(listOf("Mario.zip", "other.zip"), listed(dir))
    }

    @Test
    fun moveRefusesANameTakenInAnotherCase() {
        val from = newDir()
        val to = newDir()
        write(from, "mario.zip", content(1))
        write(to, "Mario.zip", content(2))

        assertFailsWith<TargetExistsException> { storage.move(from, "mario.zip", to) }
        assertEquals(listOf("mario.zip"), listed(from))
        assertContentEquals(content(2), read(assertNotNull(storage.child(to, "Mario.zip"))))
    }

    @Test
    fun aRenameThatOnlyChangesCaseLands() {
        val dir = newDir()
        write(dir, "mario.zip", content(1))

        val renamed = storage.rename(dir, "mario.zip", "Mario.zip")

        assertEquals(listOf("Mario.zip"), listed(dir))
        assertContentEquals(content(1), read(renamed))
    }

    @Test
    fun aRenameTheProviderWouldRewriteIsUndone() {
        val dir = newDir()
        write(dir, "a.bin", content(1))

        assertFailsWith<StorageException> { storage.rename(dir, "a.bin", "a?.bin") }
        assertEquals(listOf("a.bin"), listed(dir))
    }

    @Test
    fun aNameListedTwiceIsAnError() {
        val dir = newDir()
        write(dir, "a.bin", content(1))
        TestDocumentsProvider.listTwice = true

        assertFailsWith<StorageException> { storage.child(dir, "a.bin") }
        assertFailsWith<StorageException> { storage.delete(dir, "a.bin") }
        TestDocumentsProvider.listTwice = false
        assertEquals(listOf("a.bin"), listed(dir))
    }

    @Test
    fun aListingTheProviderHasntFinishedIsAnError() {
        val dir = newDir()
        write(dir, "a.bin", content(1))

        for (extra in listOf(DocumentsContract.EXTRA_LOADING, DocumentsContract.EXTRA_ERROR)) {
            TestDocumentsProvider.listingExtra = extra
            assertFailsWith<StorageException>(extra) { storage.list(dir) }
        }
    }
}
