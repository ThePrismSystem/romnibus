package io.github.theprismsystem.romnibus

import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.DocumentsContract
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.jobs.JobState
import io.github.theprismsystem.romnibus.core.library.FileKind
import io.github.theprismsystem.romnibus.core.library.LibraryFile
import io.github.theprismsystem.romnibus.core.library.LibraryRoot
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.storage.TestDocumentsProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@RunWith(AndroidJUnit4::class)
class LibraryScansTest {
    private val app = ApplicationProvider.getApplicationContext<RomnibusApp>()
    private val scans = LibraryScans(app)
    private val roots = mutableListOf<LibraryRoot>()
    private val name = "library-${UUID.randomUUID()}"
    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun tearDown() {
        scenario?.close()
        roots.forEach { app.library.roots.remove(it.id) }
        File(app.filesDir, name).deleteRecursively()
        File(app.filesDir, "testdocuments/a/$name").deleteRecursively()
        provider(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
    }

    private fun provider(state: Int) =
        app.packageManager.setComponentEnabledSetting(
            ComponentName(app, TestDocumentsProvider::class.java),
            state,
            PackageManager.DONT_KILL_APP,
        )

    /** Writes a ROM and a file in a media folder, which the scan leaves alone, under [dir]. */
    private fun writeLibrary(dir: Ref) {
        val snes = app.storage.createDirectory(dir, "snes")
        app.storage.openWrite(app.storage.create(snes, "Test (USA).sfc")).use {
            it.write(ByteArray(ROM_BYTES) { b -> b.toByte() })
        }
        val media = app.storage.createDirectory(snes, "media")
        app.storage.openWrite(app.storage.create(media, "skip.sfc")).use { it.write(byteArrayOf(1)) }
    }

    private fun scan(dir: Ref): LibraryFile {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        val root = runBlocking { scans.addRoot(dir) }.also { roots += it }
        awaitDone(runBlocking { scans.scan() })
        val files =
            app.library.files
                .all()
                .filter { it.rootId == root.id }
        assertEquals(listOf("snes" to "Test (USA).sfc"), files.map { it.folder to it.relPath })
        val file = files.single()
        assertEquals(FileKind.ROM, file.kind)
        assertNotNull(file.entries.single().sha1)
        assertNotNull(app.library.identities.get(file.id))
        return file
    }

    private fun awaitDone(id: JobId) {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MILLIS
        while (app.journal.job(id)?.state != JobState.DONE) {
            val state = app.journal.job(id)?.state
            check(state != JobState.FAILED) { "the job failed: ${app.journal.steps(id).mapNotNull { it.error }}" }
            check(SystemClock.uptimeMillis() < deadline) { "the job is $state, not done" }
            SystemClock.sleep(POLL_MILLIS)
        }
    }

    @Test
    fun aRootScansOnTheDevice() {
        val dir = File(app.filesDir, name).apply { mkdirs() }
        writeLibrary(Ref(dir.path))
        assertNotNull(scan(Ref(dir.path)).fileKey)
    }

    @Test
    fun aDocumentRootScansOnTheDevice() {
        provider(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        val authority = "${app.packageName}.testdocuments"
        val tree = DocumentsContract.buildTreeDocumentUri(authority, "a:")
        val dir =
            DocumentsContract.createDocument(
                app.contentResolver,
                DocumentsContract.buildDocumentUriUsingTree(tree, "a:"),
                DocumentsContract.Document.MIME_TYPE_DIR,
                name,
            )
        val ref = Ref(checkNotNull(dir).toString())
        writeLibrary(ref)
        assertNull(scan(ref).fileKey)
    }

    private companion object {
        const val ROM_BYTES = 16
        const val TIMEOUT_MILLIS = 60_000L
        const val POLL_MILLIS = 100L
    }
}
