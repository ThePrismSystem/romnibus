package io.github.theprismsystem.romnibus.roots

import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.SystemClock
import android.provider.DocumentsContract
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.theprismsystem.romnibus.DataPackUpdates
import io.github.theprismsystem.romnibus.DemoLibrary
import io.github.theprismsystem.romnibus.MainActivity
import io.github.theprismsystem.romnibus.RomnibusApp
import io.github.theprismsystem.romnibus.core.jobs.IdentifyStep
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.jobs.JobState
import io.github.theprismsystem.romnibus.core.jobs.StepSpecs
import io.github.theprismsystem.romnibus.core.library.LibraryRoot
import io.github.theprismsystem.romnibus.core.pack.DataPackManifest
import io.github.theprismsystem.romnibus.core.pack.DataPackSource
import io.github.theprismsystem.romnibus.core.pack.DataPacks
import io.github.theprismsystem.romnibus.core.pack.PackCheck
import io.github.theprismsystem.romnibus.core.pack.PackFile
import io.github.theprismsystem.romnibus.core.pack.UrlConnectionHttp
import io.github.theprismsystem.romnibus.core.storage.Hashing
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.view.PadButton
import io.github.theprismsystem.romnibus.saveCapture
import io.github.theprismsystem.romnibus.shell.Overlay
import io.github.theprismsystem.romnibus.storage.TestDocumentsProvider
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class RootsTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<RomnibusApp>()
    private val name = "roots-${UUID.randomUUID()}"
    private val dir = File(app.filesDir, name)
    private var scenario: ActivityScenario<MainActivity>? = null
    private var server: MockWebServer? = null

    @Before
    fun setUp() {
        app.resumeAsked = true
        app.rootsOffered = true
        app.shell.close()
    }

    @After
    fun tearDown() {
        scenario?.close()
        server?.close()
        app.shell.close()
        roots().filter { name in it.ref.id }.forEach { app.library.roots.remove(it.id) }
        dir.deleteRecursively()
        File(app.filesDir, "testdocuments/a/$name").deleteRecursively()
        provider(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
    }

    private fun roots(): List<LibraryRoot> = app.library.roots.all()

    private fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    private fun provider(state: Int) =
        app.packageManager.setComponentEnabledSetting(
            ComponentName(app, TestDocumentsProvider::class.java),
            state,
            PackageManager.DONT_KILL_APP,
        )

    private fun page(): RootsPage? = (app.shell.overlay.value as? Overlay.Roots)?.page

    private fun press(button: PadButton) {
        compose.runOnIdle { app.shell.key(button) }
    }

    private fun await(
        what: String,
        condition: () -> Boolean,
    ) {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MILLIS
        while (!condition()) {
            check(SystemClock.uptimeMillis() < deadline) { "timed out waiting for $what" }
            SystemClock.sleep(POLL_MILLIS)
        }
    }

    @Test
    fun theFirstRunOffersBothKindsOfAccess() {
        roots().forEach { app.library.roots.remove(it.id) }
        app.rootsOffered = false
        launch()
        await("the first-run screen") { (page() as? RootsPage.Roots)?.roots?.isEmpty() == true }
        val folders = if (app.rootAccess.access().allFiles) "Browse for a folder" else "Allow access to all files"
        compose.onNode(hasText(folders) and hasClickAction()).assertIsDisplayed()
        compose.onNode(hasText("Choose a folder") and hasClickAction()).assertIsDisplayed()
        compose.onNode(hasText("Choose where your games are")).assertIsDisplayed()
        capture("roots-first-run")
    }

    @Test
    fun aDocumentTreeBecomesARoot() {
        provider(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        val authority = "${app.packageName}.testdocuments"
        val volume = DocumentsContract.buildTreeDocumentUri(authority, "a:")
        val folder =
            DocumentsContract.createDocument(
                app.contentResolver,
                DocumentsContract.buildDocumentUriUsingTree(volume, "a:"),
                DocumentsContract.Document.MIME_TYPE_DIR,
                name,
            )
        val tree = DocumentsContract.buildTreeDocumentUri(authority, DocumentsContract.getDocumentId(folder))
        launch()
        app.roots.open()
        await("the roots screen") { page() is RootsPage.Roots }
        app.roots.addTree(tree)
        await("the folder to be a root") { roots().any { name in it.ref.id } }
        val open = app.shell.overlay.value as Overlay.Roots
        assertIs<RootNote.Added>((open.page as RootsPage.Roots).note)
        assertEquals(RootLine.Scan, open.page.lines[open.focus])
    }

    @Test
    fun removingARootKeepsItsFiles() {
        val rom =
            File(
                dir,
                "snes/Test (USA).sfc",
            ).apply { parentFile?.mkdirs() }.apply { writeBytes(byteArrayOf(1, 2, 3)) }
        app.library.roots.add(Ref(dir.path), "primary")
        launch()
        app.roots.open()
        await("the root to be listed") { page()?.lines?.firstOrNull() is RootLine.Root }
        press(PadButton.A)
        await("the question") { page() is RootsPage.Remove }
        compose.onNode(hasText("Removes it from the library. No files are deleted.")).assertIsDisplayed()
        capture("roots-remove")
        press(PadButton.A)
        await("the root to go") { roots().none { it.ref.id == dir.path } }
        await("the note") { (page() as? RootsPage.Roots)?.note is RootNote.Removed }
        assertTrue(rom.exists())
    }

    @Test
    fun removingARootTakesItsGamesOutOfTheTable() {
        val seeded = DemoLibrary.seed(app)
        try {
            app.libraryView.refresh()
            val rows = {
                app.libraryView.screen.value.tabs
                    .isNotEmpty()
            }
            await("the root's games") { rows() }
            launch()
            app.roots.open()
            await("the root to be listed") {
                page()?.lines?.any { (it as? RootLine.Root)?.root?.id == seeded.id } == true
            }
            val line = page()!!.lines.indexOfFirst { (it as? RootLine.Root)?.root?.id == seeded.id }
            repeat(line - (app.shell.overlay.value as Overlay.Roots).focus) { press(PadButton.DOWN) }
            press(PadButton.A)
            await("the question") { page() is RootsPage.Remove }
            press(PadButton.A)
            await("the root to go") { roots().none { it.id == seeded.id } }
            await("its games to leave the table") { !rows() }
        } finally {
            DemoLibrary.clear(app, seeded)
        }
    }

    @Test
    fun theFolderBrowserUsesAFolder() {
        File(dir, "Roms/snes").mkdirs()
        File(dir, "Music").mkdirs()
        launch()
        app.roots.browse(listOf(Folder("Test volume", dir.path)))
        await("the volumes") { (page() as? RootsPage.Browse)?.folders?.map { it.name } == listOf("Test volume") }
        press(PadButton.A)
        await("the volume's folders") {
            (page() as? RootsPage.Browse)?.folders?.map { it.name } ==
                listOf("Music", "Roms")
        }
        press(PadButton.DOWN)
        press(PadButton.A)
        await("the Roms folder") { (page() as? RootsPage.Browse)?.at?.name == "Roms" }
        compose.onNode(hasTestTag("folder-browser")).assertIsDisplayed()
        compose.onNode(hasText("snes")).assertIsDisplayed()
        capture("folder-browser")
        press(PadButton.B)
        await("the volume again, focused on Roms") {
            val open = app.shell.overlay.value as? Overlay.Roots
            (open?.page as? RootsPage.Browse)?.at?.name == "Test volume" && open.focus == 1
        }
        press(PadButton.A)
        await("the Roms folder again") { (page() as? RootsPage.Browse)?.at?.name == "Roms" }
        press(PadButton.Y)
        await("Roms to be a root") { roots().any { it.ref.id == File(dir, "Roms").path } }
        // The root is written off the main thread, and the page saying so follows it there.
        await("the note that Roms was added") { (page() as? RootsPage.Roots)?.note is RootNote.Added }
        compose.onNode(hasText("Scan the library") and hasClickAction()).assertIsDisplayed()
        capture("roots-list")
    }

    @Test
    fun aDataPackInstallEndsWithAScan() {
        val text =
            """clrmamepro ( name "$SNES" version "test" ) """ +
                """game ( name "Test ${UUID.randomUUID()}" rom ( name "t.sfc" size 16 crc 0000abcd ) )"""
        val asset = xz(text.toByteArray())
        val file =
            PackFile(
                kind = DataPacks.DAT,
                asset = "snes.dat.xz",
                name = SNES,
                source = "libretro-database",
                path = "metadat/no-intro/$SNES.dat",
                size = asset.size.toLong(),
                sha256 = Hashing.sha256(asset.inputStream()),
                contentSha256 = Hashing.sha256(text.byteInputStream()),
                games = 1,
            )
        val web = MockWebServer().also { server = it }
        web.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse =
                    when (request.url.encodedPath) {
                        "/repos/$REPO/releases" -> MockResponse.Builder().body(releases(web)).build()
                        "/dl/manifest.json" ->
                            MockResponse
                                .Builder()
                                .body(
                                    DataPacks.encode(
                                        DataPackManifest(DataPacks.FORMAT, "2026.12.21", emptyList(), listOf(file)),
                                    ),
                                ).build()
                        "/dl/snes.dat.xz" -> MockResponse.Builder().body(Buffer().write(asset)).build()
                        else -> MockResponse.Builder().code(NOT_FOUND).build()
                    }
            }
        web.start()
        // The job service starts in the foreground only while the app is in front.
        launch()
        val updates =
            DataPackUpdates(app, DataPackSource(UrlConnectionHttp(), web.url("/").toString().trimEnd('/'), REPO))
        val check = assertIs<PackCheck.Available>(runBlocking { updates.check(listOf("snes")) })
        val id = runBlocking { updates.install(check) }
        awaitDone(id)
        val last =
            StepSpecs.decode(
                app.journal
                    .steps(id)
                    .last()
                    .spec,
            )
        assertIs<IdentifyStep>(last)
        assertTrue((app.library.scans.identified() ?: 0) >= last.scanId)
        app.dats.remove(SNES)
    }

    /** Saves the roots screen for the visual check, named for the edition on screen. */
    private fun capture(name: String) {
        compose.waitForIdle()
        val night =
            app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        compose.onNode(hasTestTag("roots")).saveCapture("$name-${if (night) "night" else "day"}")
    }

    private fun releases(web: MockWebServer): String {
        val assets =
            listOf("manifest.json", "snes.dat.xz").joinToString(",") {
                """{"name": "$it", "browser_download_url": "${web.url("/dl/$it")}"}"""
            }
        return """[{"tag_name": "data-2026.12.21", "draft": false, "prerelease": false, "assets": [$assets]}]"""
    }

    private fun xz(bytes: ByteArray): ByteArray =
        ByteArrayOutputStream()
            .also { out -> XZOutputStream(out, LZMA2Options()).use { it.write(bytes) } }
            .toByteArray()

    private fun awaitDone(id: JobId) =
        await("the job to finish") {
            val state = app.journal.job(id)?.state
            check(state != JobState.FAILED) { "the job failed: ${app.journal.steps(id).mapNotNull { it.error }}" }
            state == JobState.DONE
        }

    private companion object {
        const val SNES = "Nintendo - Super Nintendo Entertainment System"
        const val REPO = "ThePrismSystem/romnibus"
        const val NOT_FOUND = 404
        const val TIMEOUT_MILLIS = 60_000L
        const val POLL_MILLIS = 100L
    }
}
