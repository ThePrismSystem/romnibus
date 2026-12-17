package io.github.theprismsystem.romnibus.storage

import android.content.ComponentName
import android.content.pm.PackageManager
import android.provider.DocumentsContract
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import io.github.theprismsystem.romnibus.core.storage.StorageContract
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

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

    @After
    fun removeTestDirs() {
        listOf("a", "b").forEach { root ->
            File(context.filesDir, "testdocuments/$root").listFiles()?.forEach { it.deleteRecursively() }
        }
    }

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
}
